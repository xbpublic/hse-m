package com.olderadmin.service;

import com.olderadmin.common.RequestTraceContext;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.checkin.AdminCheckInScanRequest;
import com.olderadmin.dto.checkin.AdminManualCheckInRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.ActivityBookingLog;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.QrCodeTicket;
import com.olderadmin.model.QrScanLog;
import com.olderadmin.repository.ActivityBookingLogRepository;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.QrCodeTicketRepository;
import com.olderadmin.repository.QrScanLogRepository;
import com.olderadmin.security.SecurityUtils;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class CheckInService {

    private static final String CODE_TYPE_BOOKING = "BOOKING";
    private static final String SCENE_ACTIVITY_CHECK_IN = "ACTIVITY_CHECK_IN";
    private static final String SCAN_MODE_RESOLVE = "RESOLVE";
    private static final String SCAN_MODE_CONSUME = "CONSUME";
    private static final String CHECK_IN_METHOD_SCAN = "SCAN";
    private static final String CHECK_IN_METHOD_MANUAL = "MANUAL";
    private static final String BOOKING_STATUS_BOOKED = "BOOKED";
    private static final String BOOKING_STATUS_CHECKED_IN = "CHECKED_IN";
    private static final String TICKET_STATUS_ACTIVE = "ACTIVE";
    private static final String TICKET_STATUS_EXPIRED = "EXPIRED";
    private static final String TICKET_STATUS_INVALIDATED = "INVALIDATED";
    private static final String TICKET_STATUS_CONSUMED = "CONSUMED";
    private static final Set<String> CHECK_IN_ALLOWED_OCCURRENCE_STATUSES = Set.of("PUBLISHED", "FULL");
    private static final Duration CHECK_IN_ADVANCE = Duration.ofMinutes(60);
    private static final Duration CHECK_IN_GRACE = Duration.ofMinutes(30);
    private static final Duration CONSUME_LOCK_TTL = Duration.ofSeconds(3);

    private final ActivityBookingRepository activityBookingRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final ActivityBookingLogRepository activityBookingLogRepository;
    private final QrCodeTicketRepository qrCodeTicketRepository;
    private final QrScanLogRepository qrScanLogRepository;
    private final QrCodeTicketService qrCodeTicketService;
    private final StringRedisTemplate stringRedisTemplate;
    private final TransactionTemplate transactionTemplate;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public CheckInResult scan(AdminCheckInScanRequest request) {
        String requestId = RequestTraceContext.currentRequestId();
        String scanMode = normalizeUpper(request.getScanMode());
        String sceneCode = normalizeUpper(request.getSceneCode());
        String qrContent = trimToNull(request.getQrContent());
        ParsedTicket parsedTicket = null;
        ActivityBooking booking = null;
        ActivityOccurrence occurrence = null;
        CheckInResult result = null;
        try {
            validateScanInput(scanMode, sceneCode, qrContent);
            parsedTicket = parseQrContent(qrContent);
            booking = loadBooking(parsedTicket.getTicketNo());
            occurrence = loadOccurrence(booking.getOccurrenceId());
            if (SCAN_MODE_RESOLVE.equals(scanMode)) {
                result = buildResolveResult(parsedTicket.getTicketNo(), booking, occurrence, sceneCode);
            } else {
                result = consumeBookingTicket(parsedTicket.getTicketNo(), request, sceneCode);
            }
            saveScanLog(requestId, request, parsedTicket, booking, occurrence, result, null);
            return result;
        } catch (BizException ex) {
            saveScanLog(requestId, request, parsedTicket, booking, occurrence, null, ex);
            throw ex;
        }
    }

    public CheckInResult manualCheckIn(Long bookingId, AdminManualCheckInRequest request) {
        return Objects.requireNonNull(transactionTemplate.execute(status -> {
            ActivityBooking booking = activityBookingRepository.findWithLockById(bookingId)
                    .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                            ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
            ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(booking.getOccurrenceId())
                    .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                            ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));

            ensureBookingCheckInAllowed(booking, occurrence, false);
            LocalDateTime now = LocalDateTime.now();
            applyCheckIn(booking, request.getDeviceId(), request.getGateCode(), request.getRemark(), now, CHECK_IN_METHOD_MANUAL);
            ActivityBooking savedBooking = activityBookingRepository.save(booking);
            saveBookingLog(savedBooking, "CHECK_IN", trimToNull(request.getRemark()));
            qrCodeTicketService.invalidateBookingCodes(List.of(savedBooking.getId()), "BOOKING_CHECKED_IN_MANUAL");
            evictBookingTicketKeys(savedBooking.getId(), null);
            return toResult(null, savedBooking, occurrence, SCENE_ACTIVITY_CHECK_IN, true, false, null, null);
        }), "手动签到失败");
    }

    private CheckInResult consumeBookingTicket(String ticketNo,
                                               AdminCheckInScanRequest request,
                                               String sceneCode) {
        String lockKey = consumeLockKey(ticketNo);
        if (!acquireLock(lockKey, CONSUME_LOCK_TTL)) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_REQUEST_PROCESSING, "签到处理中，请稍后重试");
        }
        try {
            return Objects.requireNonNull(transactionTemplate.execute(status -> {
                QrCodeTicket ticket = qrCodeTicketRepository.findWithLockByTicketNo(ticketNo)
                        .orElseThrow(() -> new BizException(HttpStatus.BAD_REQUEST,
                                ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效"));
                ActivityBooking booking = loadBookingWithLock(ticket);
                ActivityOccurrence occurrence = loadOccurrenceWithLock(booking.getOccurrenceId());
                ensureBookingCheckInAllowed(booking, occurrence, true);
                ensureTicketConsumable(ticket, booking, occurrence);
                LocalDateTime now = LocalDateTime.now();
                applyCheckIn(booking, request.getDeviceId(), request.getGateCode(), request.getRemark(), now, CHECK_IN_METHOD_SCAN);
                ActivityBooking savedBooking = activityBookingRepository.save(booking);

                ticket.setTicketStatus(TICKET_STATUS_CONSUMED);
                ticket.setConsumedAt(now);
                ticket.setConsumeCount(Math.max(defaultIfNull(ticket.getConsumeCount(), 0) + 1, 1));
                qrCodeTicketRepository.saveAndFlush(ticket);

                qrCodeTicketService.invalidateBookingCodes(List.of(savedBooking.getId()), "BOOKING_CHECKED_IN_SCAN");
                evictBookingTicketKeys(savedBooking.getId(), ticketNo);
                saveBookingLog(savedBooking, "CHECK_IN", trimToNull(request.getRemark()));
                return toResult(ticketNo, savedBooking, occurrence, sceneCode, true, false, null, null);
            }), "扫码签到失败");
        } finally {
            releaseLock(lockKey);
        }
    }

    private void validateScanInput(String scanMode, String sceneCode, String qrContent) {
        if (!SCAN_MODE_RESOLVE.equals(scanMode) && !SCAN_MODE_CONSUME.equals(scanMode)) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_SCAN_MODE_UNSUPPORTED, "当前扫描模式不支持");
        }
        if (!SCENE_ACTIVITY_CHECK_IN.equals(sceneCode)) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_SCENE_UNSUPPORTED, "当前签到场景不支持");
        }
        if (qrContent == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效");
        }
    }

    private ParsedTicket parseQrContent(String qrContent) {
        String[] parts = qrContent.split("\\|");
        if (parts.length != 3 || !"OA".equals(parts[0]) || !CODE_TYPE_BOOKING.equals(parts[1]) || trimToNull(parts[2]) == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效");
        }
        ParsedTicket parsed = new ParsedTicket();
        parsed.setCodeType(parts[1]);
        parsed.setTicketNo(parts[2].trim());
        return parsed;
    }

    private ActivityBooking loadBooking(String ticketNo) {
        QrCodeTicket ticket = qrCodeTicketRepository.findByTicketNo(ticketNo)
                .orElseThrow(() -> new BizException(HttpStatus.BAD_REQUEST,
                        ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效"));
        return activityBookingRepository.findById(ticket.getBookingId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_NOT_FOUND, "对应预约不存在"));
    }

    private ActivityBooking loadBookingWithLock(QrCodeTicket ticket) {
        if (ticket.getBookingId() == null) {
            throw new BizException(HttpStatus.NOT_FOUND,
                    ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_NOT_FOUND, "对应预约不存在");
        }
        return activityBookingRepository.findWithLockById(ticket.getBookingId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_NOT_FOUND, "对应预约不存在"));
    }

    private ActivityOccurrence loadOccurrence(Long occurrenceId) {
        return activityOccurrenceRepository.findById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_CHECK_IN_OCCURRENCE_NOT_FOUND, "对应场次不存在"));
    }

    private ActivityOccurrence loadOccurrenceWithLock(Long occurrenceId) {
        return activityOccurrenceRepository.findWithLockById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_CHECK_IN_OCCURRENCE_NOT_FOUND, "对应场次不存在"));
    }

    private CheckInResult buildResolveResult(String ticketNo,
                                             ActivityBooking booking,
                                             ActivityOccurrence occurrence,
                                             String sceneCode) {
        DenyInfo denyInfo = resolveDenyInfo(loadTicketForResolve(ticketNo), booking, occurrence);
        boolean alreadyCheckedIn = BOOKING_STATUS_CHECKED_IN.equals(booking.getBookingStatus());
        return toResult(ticketNo, booking, occurrence, sceneCode, alreadyCheckedIn, alreadyCheckedIn,
                denyInfo == null ? null : denyInfo.getCode(),
                denyInfo == null ? null : denyInfo.getMessage());
    }

    private QrCodeTicket loadTicketForResolve(String ticketNo) {
        return qrCodeTicketRepository.findByTicketNo(ticketNo)
                .orElseThrow(() -> new BizException(HttpStatus.BAD_REQUEST,
                        ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效"));
    }

    private DenyInfo resolveDenyInfo(QrCodeTicket ticket,
                                     ActivityBooking booking,
                                     ActivityOccurrence occurrence) {
        if (ticket.getExpiresAt() != null && !ticket.getExpiresAt().isAfter(LocalDateTime.now())) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_CODE_EXPIRED, "二维码已过期");
        }
        if (BOOKING_STATUS_CHECKED_IN.equals(booking.getBookingStatus())) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE, "已完成签到，请勿重复操作");
        }
        if (!BOOKING_STATUS_BOOKED.equals(booking.getBookingStatus())) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        if (!CHECK_IN_ALLOWED_OCCURRENCE_STATUSES.contains(normalizeUpper(occurrence.getOccurrenceStatus()))) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime openTime = occurrence.getStartTime() == null ? null : occurrence.getStartTime().minus(CHECK_IN_ADVANCE);
        LocalDateTime closeTime = occurrence.getEndTime() == null ? null : occurrence.getEndTime().plus(CHECK_IN_GRACE);
        if (openTime == null || closeTime == null || now.isBefore(openTime) || now.isAfter(closeTime)) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        if (TICKET_STATUS_CONSUMED.equals(normalizeUpper(ticket.getTicketStatus()))) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_CODE_CONSUMED, "二维码已使用");
        }
        if (TICKET_STATUS_INVALIDATED.equals(normalizeUpper(ticket.getTicketStatus()))) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        if (TICKET_STATUS_EXPIRED.equals(normalizeUpper(ticket.getTicketStatus()))) {
            return new DenyInfo(ErrorCodes.ACTIVITY_CHECK_IN_CODE_EXPIRED, "二维码已过期");
        }
        return null;
    }

    private void ensureBookingCheckInAllowed(ActivityBooking booking,
                                             ActivityOccurrence occurrence,
                                             boolean scanMode) {
        if (BOOKING_STATUS_CHECKED_IN.equals(booking.getBookingStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE, "已完成签到，请勿重复操作");
        }
        if (!BOOKING_STATUS_BOOKED.equals(booking.getBookingStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        String occurrenceStatus = normalizeUpper(occurrence.getOccurrenceStatus());
        if (!CHECK_IN_ALLOWED_OCCURRENCE_STATUSES.contains(occurrenceStatus)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime openTime = occurrence.getStartTime() == null ? null : occurrence.getStartTime().minus(CHECK_IN_ADVANCE);
        LocalDateTime closeTime = occurrence.getEndTime() == null ? null : occurrence.getEndTime().plus(CHECK_IN_GRACE);
        if (openTime == null || closeTime == null || now.isBefore(openTime) || now.isAfter(closeTime)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        if (scanMode && trimToNull(booking.getCheckInMethod()) != null && booking.getCheckInAt() != null) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE, "已完成签到，请勿重复操作");
        }
    }

    private void ensureTicketConsumable(QrCodeTicket ticket,
                                        ActivityBooking booking,
                                        ActivityOccurrence occurrence) {
        String ticketStatus = normalizeUpper(ticket.getTicketStatus());
        LocalDateTime now = LocalDateTime.now();
        if (ticket.getExpiresAt() != null && !ticket.getExpiresAt().isAfter(now)) {
            ticket.setTicketStatus(TICKET_STATUS_EXPIRED);
            ticket.setInvalidatedAt(now);
            ticket.setInvalidatedReason("EXPIRED");
            qrCodeTicketRepository.save(ticket);
            evictBookingTicketKeys(booking.getId(), ticket.getTicketNo());
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_EXPIRED, "二维码已过期");
        }
        if (TICKET_STATUS_CONSUMED.equals(ticketStatus) || BOOKING_STATUS_CHECKED_IN.equals(booking.getBookingStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE, "已完成签到，请勿重复操作");
        }
        if (TICKET_STATUS_INVALIDATED.equals(ticketStatus)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_NOT_ALLOWED, "当前不允许签到");
        }
        if (TICKET_STATUS_EXPIRED.equals(ticketStatus)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_EXPIRED, "二维码已过期");
        }
        if (!CODE_TYPE_BOOKING.equals(normalizeUpper(ticket.getCodeType()))
                || !SCENE_ACTIVITY_CHECK_IN.equals(normalizeUpper(ticket.getSceneCode()))) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效");
        }
        if (!Objects.equals(ticket.getOccurrenceId(), occurrence.getId())
                || !Objects.equals(ticket.getBookingId(), booking.getId())) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID, "二维码无效");
        }
    }

    private void applyCheckIn(ActivityBooking booking,
                              String deviceId,
                              String gateCode,
                              String remark,
                              LocalDateTime now,
                              String method) {
        booking.setBookingStatus(BOOKING_STATUS_CHECKED_IN);
        booking.setCheckInAt(now);
        booking.setCheckInMethod(method);
        booking.setCheckInOperatorId(currentOperatorId());
        booking.setCheckInOperatorName(currentOperatorName());
        booking.setCheckInDeviceId(trimToNull(deviceId));
        booking.setCheckInGateCode(trimToNull(gateCode));
        booking.setCheckInRemark(trimToNull(remark));
    }

    private void saveBookingLog(ActivityBooking booking, String actionType, String remark) {
        ActivityBookingLog log = new ActivityBookingLog();
        log.setBookingId(booking.getId());
        log.setOccurrenceId(booking.getOccurrenceId());
        log.setActionType(actionType);
        log.setOperatorType("ADMIN");
        log.setOperatorId(currentOperatorId());
        log.setOperatorName(currentOperatorName());
        log.setActionRemark(remark);
        activityBookingLogRepository.save(log);
    }

    private void saveScanLog(String requestId,
                             AdminCheckInScanRequest request,
                             ParsedTicket parsedTicket,
                             ActivityBooking booking,
                             ActivityOccurrence occurrence,
                             CheckInResult result,
                             BizException exception) {
        QrScanLog log = new QrScanLog();
        log.setRequestId(trimToNull(requestId));
        log.setTicketNo(parsedTicket == null ? null : parsedTicket.getTicketNo());
        log.setCodeType(parsedTicket == null ? null : parsedTicket.getCodeType());
        log.setSceneCode(normalizeUpper(request.getSceneCode()) == null ? SCENE_ACTIVITY_CHECK_IN : normalizeUpper(request.getSceneCode()));
        log.setScanMode(normalizeUpper(request.getScanMode()) == null ? SCAN_MODE_RESOLVE : normalizeUpper(request.getScanMode()));
        log.setBookingId(booking == null ? null : booking.getId());
        log.setOccurrenceId(occurrence == null ? null : occurrence.getId());
        log.setUserId(booking == null ? null : booking.getUserId());
        log.setDeviceId(trimToNull(request.getDeviceId()));
        log.setDeviceName(trimToNull(request.getDeviceName()));
        log.setGateCode(trimToNull(request.getGateCode()));
        log.setOperatorId(currentOperatorId());
        log.setOperatorName(currentOperatorName());
        log.setScannedAt(LocalDateTime.now());
        if (exception == null) {
            if (result != null && result.isCanCheckIn()) {
                log.setScanResult("SUCCESS");
            } else if (result != null && result.isAlreadyCheckedIn()) {
                log.setScanResult("REPEATED");
            } else {
                log.setScanResult("DENIED");
            }
            log.setResultCode(result == null ? null : trimToNull(result.getDenyCode()));
            log.setDenyReason(result == null ? null : trimToNull(result.getDenyReason()));
        } else {
            log.setScanResult(mapFailureScanResult(exception.getCode()));
            log.setResultCode(exception.getCode());
            log.setDenyReason(exception.getMessage());
        }
        qrScanLogRepository.save(log);
    }

    private String mapFailureScanResult(String code) {
        if (ErrorCodes.ACTIVITY_CHECK_IN_CODE_INVALID.equals(code)) {
            return "INVALID";
        }
        if (ErrorCodes.ACTIVITY_CHECK_IN_CODE_EXPIRED.equals(code)) {
            return "EXPIRED";
        }
        if (ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE.equals(code)) {
            return "REPEATED";
        }
        return "DENIED";
    }

    private CheckInResult toResult(String ticketNo,
                                   ActivityBooking booking,
                                   ActivityOccurrence occurrence,
                                   String sceneCode,
                                   boolean alreadyCheckedIn,
                                   boolean repeated,
                                   String denyCode,
                                   String denyReason) {
        CheckInResult result = new CheckInResult();
        result.setSceneCode(sceneCode);
        result.setCodeType(CODE_TYPE_BOOKING);
        result.setTicketNo(ticketNo);
        result.setBookingId(booking.getId());
        result.setBookingNo(booking.getBookingNo());
        result.setBookingStatus(booking.getBookingStatus());
        result.setOccurrenceId(booking.getOccurrenceId());
        result.setOccurrenceTitle(booking.getOccurrenceTitle());
        result.setVenueName(booking.getVenueName());
        result.setUserId(booking.getUserId());
        result.setUserName(booking.getUserName());
        result.setUserMobileMasked(maskMobile(booking.getUserMobile()));
        result.setAlreadyCheckedIn(alreadyCheckedIn || BOOKING_STATUS_CHECKED_IN.equals(booking.getBookingStatus()));
        result.setCanCheckIn(denyCode == null && BOOKING_STATUS_BOOKED.equals(booking.getBookingStatus()));
        result.setCheckInTime(booking.getCheckInAt());
        result.setCheckInMethod(booking.getCheckInMethod());
        result.setOperatorId(booking.getCheckInOperatorId());
        result.setOperatorName(booking.getCheckInOperatorName());
        result.setRepeated(repeated);
        result.setDenyCode(denyCode);
        result.setDenyReason(denyReason);
        return result;
    }

    private boolean acquireLock(String key, Duration ttl) {
        try {
            Boolean success = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
            return Boolean.TRUE.equals(success);
        } catch (RuntimeException ex) {
            ReentrantLock localLock = localLocks.computeIfAbsent(key, ignored -> new ReentrantLock());
            try {
                return localLock.tryLock(Math.max(ttl.getSeconds(), 1), TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    private void releaseLock(String key) {
        try {
            stringRedisTemplate.delete(key);
            return;
        } catch (RuntimeException ignored) {
        }
        ReentrantLock localLock = localLocks.get(key);
        if (localLock != null && localLock.isHeldByCurrentThread()) {
            localLock.unlock();
        }
    }

    private void evictBookingTicketKeys(Long bookingId, String currentTicketNo) {
        try {
            stringRedisTemplate.delete(activeBookingKey(bookingId));
            if (currentTicketNo != null) {
                stringRedisTemplate.delete(ticketKey(currentTicketNo));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private String activeBookingKey(Long bookingId) {
        return "qr:booking:active:" + bookingId;
    }

    private String ticketKey(String ticketNo) {
        return "qr:ticket:" + ticketNo;
    }

    private String consumeLockKey(String ticketNo) {
        return "qr:consume-lock:" + ticketNo;
    }

    private Long currentOperatorId() {
        return SecurityUtils.currentUser().getUserId();
    }

    private String currentOperatorName() {
        return SecurityUtils.currentUser().getRealName();
    }

    private String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return mobile;
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    private Integer defaultIfNull(Integer value, Integer defaultValue) {
        return value == null ? defaultValue : value;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeUpper(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.toUpperCase();
    }

    @Data
    private static class ParsedTicket {
        private String codeType;
        private String ticketNo;
    }

    @Data
    private static class DenyInfo {
        private final String code;
        private final String message;
    }

    @Data
    public static class CheckInResult {
        private String sceneCode;
        private String codeType;
        private String ticketNo;
        private Long bookingId;
        private String bookingNo;
        private String bookingStatus;
        private Long occurrenceId;
        private String occurrenceTitle;
        private String venueName;
        private Long userId;
        private String userName;
        private String userMobileMasked;
        private boolean alreadyCheckedIn;
        private boolean canCheckIn;
        private LocalDateTime checkInTime;
        private String checkInMethod;
        private Long operatorId;
        private String operatorName;
        private boolean repeated;
        private String denyCode;
        private String denyReason;
    }
}
