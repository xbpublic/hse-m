package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.QrCodeTicket;
import com.olderadmin.model.UserAccount;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.QrCodeTicketRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class QrCodeTicketService {

    private static final String CODE_TYPE_BOOKING = "BOOKING";
    private static final String CODE_TYPE_IDENTITY = "IDENTITY";
    private static final String TICKET_STATUS_ACTIVE = "ACTIVE";
    private static final String TICKET_STATUS_EXPIRED = "EXPIRED";
    private static final String TICKET_STATUS_INVALIDATED = "INVALIDATED";
    private static final String SCENE_ACTIVITY_CHECK_IN = "ACTIVITY_CHECK_IN";
    private static final DateTimeFormatter TICKET_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final Duration BOOKING_CODE_TTL = Duration.ofSeconds(120);
    private static final Duration IDENTITY_CODE_TTL = Duration.ofSeconds(120);
    private static final Duration ISSUE_LOCK_TTL = Duration.ofSeconds(3);
    private static final Duration WAIT_RETRY_INTERVAL = Duration.ofMillis(80);
    private static final int WAIT_RETRY_TIMES = 5;

    private final QrCodeTicketRepository qrCodeTicketRepository;
    private final ActivityBookingRepository activityBookingRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public IdentityCodeView getOrCreateIdentityCode(UserAccount account) {
        if (account == null) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "账号不存在");
        }
        Long userId = account.getId();
        Optional<TicketSnapshot> cached = loadActiveIdentityTicketSnapshot(userId, LocalDateTime.now());
        if (cached.isPresent()) {
            return toIdentityCodeView(cached.get(), account, true);
        }

        String lockKey = issueIdentityLockKey(userId);
        if (!acquireLock(lockKey, ISSUE_LOCK_TTL)) {
            Optional<TicketSnapshot> retried = waitForActiveIdentityTicket(userId);
            if (retried.isPresent()) {
                return toIdentityCodeView(retried.get(), account, true);
            }
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_REQUEST_PROCESSING, "身份码生成中，请稍后重试");
        }
        try {
            IdentityCodeView result = transactionTemplate.execute(status -> issueIdentityCodeInTransaction(account));
            if (result == null) {
                throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR,
                        ErrorCodes.SYSTEM_ERROR, "身份码生成失败");
            }
            return result;
        } finally {
            releaseLock(lockKey);
        }
    }

    public BookingCodeView getOrCreateBookingCode(Long userId, Long bookingId) {
        ActivityBooking booking = activityBookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
        ActivityOccurrence occurrence = activityOccurrenceRepository.findById(booking.getOccurrenceId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        ensureBookingCodeAvailable(booking, occurrence);

        Optional<TicketSnapshot> cached = loadActiveTicketSnapshot(bookingId, LocalDateTime.now());
        if (cached.isPresent()) {
            return toBookingCodeView(cached.get(), booking, occurrence, true);
        }

        String lockKey = issueLockKey(bookingId);
        if (!acquireLock(lockKey, ISSUE_LOCK_TTL)) {
            Optional<TicketSnapshot> retried = waitForActiveTicket(bookingId);
            if (retried.isPresent()) {
                return toBookingCodeView(retried.get(), booking, occurrence, true);
            }
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_CHECK_IN_CODE_REQUEST_PROCESSING, "预约码生成中，请稍后重试");
        }
        try {
            BookingCodeView result = transactionTemplate.execute(status -> issueBookingCodeInTransaction(userId, bookingId));
            if (result == null) {
                throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR,
                        ErrorCodes.SYSTEM_ERROR, "预约码生成失败");
            }
            return result;
        } finally {
            releaseLock(lockKey);
        }
    }

    public boolean isBookingCodeAvailable(ActivityBooking booking, ActivityOccurrence occurrence) {
        return "BOOKED".equals(booking.getBookingStatus())
                && !"CANCELLED".equals(occurrence.getOccurrenceStatus())
                && occurrence.getEndTime() != null
                && LocalDateTime.now().isBefore(occurrence.getEndTime());
    }

    public void invalidateBookingCodes(Collection<Long> bookingIds, String reason) {
        if (bookingIds == null || bookingIds.isEmpty()) {
            return;
        }
        List<QrCodeTicket> activeTickets = qrCodeTicketRepository
                .findByBookingIdInAndCodeTypeAndTicketStatus(bookingIds, CODE_TYPE_BOOKING, TICKET_STATUS_ACTIVE);
        if (activeTickets.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<String> cacheKeys = new ArrayList<>();
        for (QrCodeTicket ticket : activeTickets) {
            ticket.setTicketStatus(TICKET_STATUS_INVALIDATED);
            ticket.setInvalidatedAt(now);
            ticket.setInvalidatedReason(trimToNull(reason));
            cacheKeys.add(ticketKey(ticket.getTicketNo()));
            if (ticket.getBookingId() != null) {
                cacheKeys.add(activeBookingKey(ticket.getBookingId()));
            }
        }
        qrCodeTicketRepository.saveAll(activeTickets);
        deleteKeys(cacheKeys);
    }

    private BookingCodeView issueBookingCodeInTransaction(Long userId, Long bookingId) {
        ActivityBooking booking = activityBookingRepository.findWithLockById(bookingId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
        if (!Objects.equals(booking.getUserId(), userId)) {
            throw new BizException(HttpStatus.NOT_FOUND,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在");
        }
        ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(booking.getOccurrenceId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        ensureBookingCodeAvailable(booking, occurrence);

        Optional<TicketSnapshot> existing = normalizeAndPickActiveTicket(bookingId, LocalDateTime.now());
        if (existing.isPresent()) {
            return toBookingCodeView(existing.get(), booking, occurrence, true);
        }

        QrCodeTicket ticket = new QrCodeTicket();
        ticket.setTicketNo(generateTicketNo());
        ticket.setCodeType(CODE_TYPE_BOOKING);
        ticket.setTicketStatus(TICKET_STATUS_ACTIVE);
        ticket.setUserId(userId);
        ticket.setBookingId(booking.getId());
        ticket.setOccurrenceId(occurrence.getId());
        ticket.setSceneCode(SCENE_ACTIVITY_CHECK_IN);
        ticket.setPayloadVersion(1);
        ticket.setExpiresAt(LocalDateTime.now().plus(BOOKING_CODE_TTL));
        ticket.setConsumeCount(0);
        ticket.setMaxConsumeCount(1);
        ticket.setCreatedBy("USER_API");
        QrCodeTicket saved = qrCodeTicketRepository.save(ticket);
        TicketSnapshot snapshot = toSnapshot(saved);
        cacheActiveTicket(snapshot);
        return toBookingCodeView(snapshot, booking, occurrence, false);
    }

    private Optional<TicketSnapshot> waitForActiveTicket(Long bookingId) {
        for (int i = 0; i < WAIT_RETRY_TIMES; i++) {
            try {
                Thread.sleep(WAIT_RETRY_INTERVAL.toMillis());
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
            Optional<TicketSnapshot> ticket = loadActiveTicketSnapshot(bookingId, LocalDateTime.now());
            if (ticket.isPresent()) {
                return ticket;
            }
        }
        return Optional.empty();
    }

    private Optional<TicketSnapshot> waitForActiveIdentityTicket(Long userId) {
        for (int i = 0; i < WAIT_RETRY_TIMES; i++) {
            try {
                Thread.sleep(WAIT_RETRY_INTERVAL.toMillis());
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
            Optional<TicketSnapshot> ticket = loadActiveIdentityTicketSnapshot(userId, LocalDateTime.now());
            if (ticket.isPresent()) {
                return ticket;
            }
        }
        return Optional.empty();
    }

    private Optional<TicketSnapshot> loadActiveTicketSnapshot(Long bookingId, LocalDateTime now) {
        String activeTicketNo = null;
        try {
            activeTicketNo = stringRedisTemplate.opsForValue().get(activeBookingKey(bookingId));
        } catch (RuntimeException ignored) {
        }
        if (activeTicketNo != null && !activeTicketNo.isBlank()) {
            TicketCachePayload cached = getCache(ticketKey(activeTicketNo), TicketCachePayload.class);
            if (cached != null && isActive(cached, now)) {
                return Optional.of(toSnapshot(cached));
            }
            deleteKeys(List.of(activeBookingKey(bookingId), ticketKey(activeTicketNo)));
        }
        return normalizeAndPickActiveTicket(bookingId, now);
    }

    private Optional<TicketSnapshot> loadActiveIdentityTicketSnapshot(Long userId, LocalDateTime now) {
        String activeTicketNo = null;
        try {
            activeTicketNo = stringRedisTemplate.opsForValue().get(activeUserKey(userId));
        } catch (RuntimeException ignored) {
        }
        if (activeTicketNo != null && !activeTicketNo.isBlank()) {
            TicketCachePayload cached = getCache(ticketKey(activeTicketNo), TicketCachePayload.class);
            if (cached != null && isActive(cached, now)) {
                return Optional.of(toSnapshot(cached));
            }
            deleteKeys(List.of(activeUserKey(userId), ticketKey(activeTicketNo)));
        }
        return normalizeAndPickActiveIdentityTicket(userId, now);
    }

    private Optional<TicketSnapshot> normalizeAndPickActiveTicket(Long bookingId, LocalDateTime now) {
        List<QrCodeTicket> activeTickets = qrCodeTicketRepository
                .findByBookingIdAndCodeTypeAndTicketStatusOrderByIdDesc(bookingId, CODE_TYPE_BOOKING, TICKET_STATUS_ACTIVE);
        if (activeTickets.isEmpty()) {
            return Optional.empty();
        }
        QrCodeTicket reusable = null;
        boolean hasStaleTickets = false;
        LocalDateTime operatedAt = LocalDateTime.now();
        List<String> cacheKeys = new ArrayList<>();
        for (QrCodeTicket ticket : activeTickets) {
            if (ticket.getExpiresAt() != null && ticket.getExpiresAt().isAfter(now) && reusable == null) {
                reusable = ticket;
                continue;
            }
            if (ticket.getExpiresAt() != null && !ticket.getExpiresAt().isAfter(now)) {
                ticket.setTicketStatus(TICKET_STATUS_EXPIRED);
                ticket.setInvalidatedAt(operatedAt);
                ticket.setInvalidatedReason("EXPIRED");
            } else {
                ticket.setTicketStatus(TICKET_STATUS_INVALIDATED);
                ticket.setInvalidatedAt(operatedAt);
                ticket.setInvalidatedReason("SUPERSEDED");
            }
            hasStaleTickets = true;
            cacheKeys.add(ticketKey(ticket.getTicketNo()));
        }
        if (reusable != null) {
            cacheActiveTicket(toSnapshot(reusable));
        }
        if (hasStaleTickets) {
            qrCodeTicketRepository.saveAll(activeTickets);
            if (reusable == null) {
                cacheKeys.add(activeBookingKey(bookingId));
            }
            deleteKeys(cacheKeys);
        }
        return Optional.ofNullable(reusable).map(this::toSnapshot);
    }

    private Optional<TicketSnapshot> normalizeAndPickActiveIdentityTicket(Long userId, LocalDateTime now) {
        List<QrCodeTicket> activeTickets = qrCodeTicketRepository
                .findByUserIdAndCodeTypeAndTicketStatusOrderByIdDesc(userId, CODE_TYPE_IDENTITY, TICKET_STATUS_ACTIVE);
        if (activeTickets.isEmpty()) {
            return Optional.empty();
        }
        QrCodeTicket reusable = null;
        boolean hasStaleTickets = false;
        LocalDateTime operatedAt = LocalDateTime.now();
        List<String> cacheKeys = new ArrayList<>();
        for (QrCodeTicket ticket : activeTickets) {
            if (ticket.getExpiresAt() != null && ticket.getExpiresAt().isAfter(now) && reusable == null) {
                reusable = ticket;
                continue;
            }
            if (ticket.getExpiresAt() != null && !ticket.getExpiresAt().isAfter(now)) {
                ticket.setTicketStatus(TICKET_STATUS_EXPIRED);
                ticket.setInvalidatedAt(operatedAt);
                ticket.setInvalidatedReason("EXPIRED");
            } else {
                ticket.setTicketStatus(TICKET_STATUS_INVALIDATED);
                ticket.setInvalidatedAt(operatedAt);
                ticket.setInvalidatedReason("SUPERSEDED");
            }
            hasStaleTickets = true;
            cacheKeys.add(ticketKey(ticket.getTicketNo()));
        }
        if (reusable != null) {
            cacheActiveIdentityTicket(toSnapshot(reusable));
        }
        if (hasStaleTickets) {
            qrCodeTicketRepository.saveAll(activeTickets);
            if (reusable == null) {
                cacheKeys.add(activeUserKey(userId));
            }
            deleteKeys(cacheKeys);
        }
        return Optional.ofNullable(reusable).map(this::toSnapshot);
    }

    private void ensureBookingCodeAvailable(ActivityBooking booking, ActivityOccurrence occurrence) {
        if (!isBookingCodeAvailable(booking, occurrence)) {
            invalidateBookingCodes(List.of(booking.getId()), "BOOKING_CODE_UNAVAILABLE");
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_CODE_UNAVAILABLE, "当前预约不可生成预约码");
        }
    }

    private IdentityCodeView issueIdentityCodeInTransaction(UserAccount account) {
        Long userId = account.getId();
        Optional<TicketSnapshot> existing = normalizeAndPickActiveIdentityTicket(userId, LocalDateTime.now());
        if (existing.isPresent()) {
            return toIdentityCodeView(existing.get(), account, true);
        }

        QrCodeTicket ticket = new QrCodeTicket();
        ticket.setTicketNo(generateTicketNo("IDQR"));
        ticket.setCodeType(CODE_TYPE_IDENTITY);
        ticket.setTicketStatus(TICKET_STATUS_ACTIVE);
        ticket.setUserId(userId);
        ticket.setBookingId(null);
        ticket.setOccurrenceId(null);
        ticket.setSceneCode(SCENE_ACTIVITY_CHECK_IN);
        ticket.setPayloadVersion(1);
        ticket.setExpiresAt(LocalDateTime.now().plus(IDENTITY_CODE_TTL));
        ticket.setConsumeCount(0);
        ticket.setMaxConsumeCount(1);
        ticket.setCreatedBy("USER_API");
        QrCodeTicket saved = qrCodeTicketRepository.save(ticket);
        TicketSnapshot snapshot = toSnapshot(saved);
        cacheActiveIdentityTicket(snapshot);
        return toIdentityCodeView(snapshot, account, false);
    }

    private BookingCodeView toBookingCodeView(TicketSnapshot snapshot,
                                              ActivityBooking booking,
                                              ActivityOccurrence occurrence,
                                              boolean reused) {
        BookingCodeView view = new BookingCodeView();
        view.setBookingId(booking.getId());
        view.setOccurrenceId(booking.getOccurrenceId());
        view.setCodeType(CODE_TYPE_BOOKING);
        view.setTicketNo(snapshot.getTicketNo());
        view.setQrContent(qrContent(CODE_TYPE_BOOKING, snapshot.getTicketNo()));
        view.setExpiresAt(snapshot.getExpiresAt());
        view.setRefreshAfter(snapshot.getExpiresAt().minusSeconds(30));
        view.setReused(reused);
        view.setBookingStatus(booking.getBookingStatus());
        view.setOccurrenceStatus(occurrence.getOccurrenceStatus());
        view.setOccurrenceTitle(booking.getOccurrenceTitle());
        view.setVenueName(booking.getVenueName());
        view.setStartTime(booking.getOccurrenceStartTime());
        view.setEndTime(booking.getOccurrenceEndTime());
        return view;
    }

    private IdentityCodeView toIdentityCodeView(TicketSnapshot snapshot, UserAccount account, boolean reused) {
        IdentityCodeView view = new IdentityCodeView();
        view.setUserId(account.getId());
        view.setUserName(account.getRealName() == null ? account.getDisplayName() : account.getRealName());
        view.setUserMobileMasked(maskMobile(account.getMobile()));
        view.setCodeType(CODE_TYPE_IDENTITY);
        view.setSceneCode(SCENE_ACTIVITY_CHECK_IN);
        view.setTicketNo(snapshot.getTicketNo());
        view.setQrContent(qrContent(CODE_TYPE_IDENTITY, snapshot.getTicketNo()));
        view.setExpiresAt(snapshot.getExpiresAt());
        view.setRefreshAfter(snapshot.getExpiresAt().minusSeconds(30));
        view.setReused(reused);
        return view;
    }

    private void cacheActiveTicket(TicketSnapshot snapshot) {
        Duration ttl = Duration.between(LocalDateTime.now(), snapshot.getExpiresAt());
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        putCache(ticketKey(snapshot.getTicketNo()), new TicketCachePayload(
                snapshot.getTicketNo(),
                CODE_TYPE_BOOKING,
                TICKET_STATUS_ACTIVE,
                snapshot.getUserId(),
                snapshot.getBookingId(),
                snapshot.getOccurrenceId(),
                snapshot.getExpiresAt(),
                1
        ), ttl);
        try {
            stringRedisTemplate.opsForValue().set(activeBookingKey(snapshot.getBookingId()), snapshot.getTicketNo(), ttl);
        } catch (RuntimeException ignored) {
        }
    }

    private void cacheActiveIdentityTicket(TicketSnapshot snapshot) {
        Duration ttl = Duration.between(LocalDateTime.now(), snapshot.getExpiresAt());
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        putCache(ticketKey(snapshot.getTicketNo()), new TicketCachePayload(
                snapshot.getTicketNo(),
                CODE_TYPE_IDENTITY,
                TICKET_STATUS_ACTIVE,
                snapshot.getUserId(),
                snapshot.getBookingId(),
                snapshot.getOccurrenceId(),
                snapshot.getExpiresAt(),
                1
        ), ttl);
        try {
            stringRedisTemplate.opsForValue().set(activeUserKey(snapshot.getUserId()), snapshot.getTicketNo(), ttl);
        } catch (RuntimeException ignored) {
        }
    }

    private TicketSnapshot toSnapshot(QrCodeTicket ticket) {
        TicketSnapshot snapshot = new TicketSnapshot();
        snapshot.setTicketNo(ticket.getTicketNo());
        snapshot.setUserId(ticket.getUserId());
        snapshot.setBookingId(ticket.getBookingId());
        snapshot.setOccurrenceId(ticket.getOccurrenceId());
        snapshot.setExpiresAt(ticket.getExpiresAt());
        return snapshot;
    }

    private TicketSnapshot toSnapshot(TicketCachePayload cached) {
        TicketSnapshot snapshot = new TicketSnapshot();
        snapshot.setTicketNo(cached.getTicketNo());
        snapshot.setUserId(cached.getUserId());
        snapshot.setBookingId(cached.getBookingId());
        snapshot.setOccurrenceId(cached.getOccurrenceId());
        snapshot.setExpiresAt(cached.getExpiresAt());
        return snapshot;
    }

    private boolean isActive(TicketCachePayload cached, LocalDateTime now) {
        return TICKET_STATUS_ACTIVE.equals(cached.getTicketStatus())
                && cached.getExpiresAt() != null
                && cached.getExpiresAt().isAfter(now);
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

    private void deleteKeys(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        try {
            stringRedisTemplate.delete(keys);
        } catch (RuntimeException ignored) {
        }
    }

    private <T> T getCache(String key, Class<T> clazz) {
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            return objectMapper.readValue(raw, clazz);
        } catch (RuntimeException | JsonProcessingException ex) {
            return null;
        }
    }

    private void putCache(String key, Object value, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (RuntimeException | JsonProcessingException ignored) {
        }
    }

    private String qrContent(String ticketNo) {
        return qrContent(CODE_TYPE_BOOKING, ticketNo);
    }

    private String qrContent(String codeType, String ticketNo) {
        return "OA|" + codeType + "|" + ticketNo;
    }

    private String generateTicketNo() {
        return generateTicketNo("BKQR");
    }

    private String generateTicketNo(String prefix) {
        return prefix + "_" + TICKET_TIME.format(LocalDateTime.now()) + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private String activeBookingKey(Long bookingId) {
        return "qr:booking:active:" + bookingId;
    }

    private String issueLockKey(Long bookingId) {
        return "qr:booking:issue-lock:" + bookingId;
    }

    private String issueIdentityLockKey(Long userId) {
        return "qr:user:issue-lock:" + userId;
    }

    private String ticketKey(String ticketNo) {
        return "qr:ticket:" + ticketNo;
    }

    private String activeUserKey(Long userId) {
        return "qr:user:active:" + userId + ":" + CODE_TYPE_IDENTITY;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return mobile;
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    @Data
    public static class BookingCodeView {
        private Long bookingId;
        private Long occurrenceId;
        private String codeType;
        private String ticketNo;
        private String qrContent;
        private LocalDateTime expiresAt;
        private LocalDateTime refreshAfter;
        private boolean reused;
        private String bookingStatus;
        private String occurrenceStatus;
        private String occurrenceTitle;
        private String venueName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
    }

    @Data
    public static class IdentityCodeView {
        private Long userId;
        private String userName;
        private String userMobileMasked;
        private String codeType;
        private String sceneCode;
        private String ticketNo;
        private String qrContent;
        private LocalDateTime expiresAt;
        private LocalDateTime refreshAfter;
        private boolean reused;
    }

    @Data
    private static class TicketSnapshot {
        private String ticketNo;
        private Long userId;
        private Long bookingId;
        private Long occurrenceId;
        private LocalDateTime expiresAt;
    }

    @Data
    private static class TicketCachePayload {
        private String ticketNo;
        private String codeType;
        private String ticketStatus;
        private Long userId;
        private Long bookingId;
        private Long occurrenceId;
        private LocalDateTime expiresAt;
        private Integer payloadVersion;

        private TicketCachePayload() {
        }

        private TicketCachePayload(String ticketNo,
                                   String codeType,
                                   String ticketStatus,
                                   Long userId,
                                   Long bookingId,
                                   Long occurrenceId,
                                   LocalDateTime expiresAt,
                                   Integer payloadVersion) {
            this.ticketNo = ticketNo;
            this.codeType = codeType;
            this.ticketStatus = ticketStatus;
            this.userId = userId;
            this.bookingId = bookingId;
            this.occurrenceId = occurrenceId;
            this.expiresAt = expiresAt;
            this.payloadVersion = payloadVersion;
        }
    }
}
