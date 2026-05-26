package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.config.AuthChannelProperties;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.model.WechatBookingReminderPreference;
import com.olderadmin.model.WechatSubscriptionAuthorization;
import com.olderadmin.model.WechatSubscriptionSendLog;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.repository.WechatBookingReminderPreferenceRepository;
import com.olderadmin.repository.WechatSubscriptionAuthorizationRepository;
import com.olderadmin.repository.WechatSubscriptionSendLogRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WechatActivityReminderService {

    private static final String SCENE = "ACTIVITY_REMINDER";
    private static final String STATUS_ACCEPT = "ACCEPT";
    private static final String STATUS_SENT = "SENT";
    private static final List<String> REMINDABLE_BOOKING_STATUSES = List.of("BOOKED");
    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter WECHAT_TIME_TEXT = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm");
    private static final DateTimeFormatter TIME_TEXT = DateTimeFormatter.ofPattern("HH:mm");

    private final AuthChannelProperties authChannelProperties;
    private final ActivityBookingRepository activityBookingRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserAuthBindingRepository userAuthBindingRepository;
    private final WechatSubscriptionAuthorizationRepository authorizationRepository;
    private final WechatBookingReminderPreferenceRepository bookingReminderPreferenceRepository;
    private final WechatSubscriptionSendLogRepository sendLogRepository;
    private final WechatAuthService wechatAuthService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(cron = "${app.auth.wechat.subscribe.today-cron:0 30 8 * * ?}",
            zone = "${app.auth.wechat.subscribe.zone-id:Asia/Shanghai}")
    public void scheduledTodayReminder() {
        ReminderRunSummary summary = sendReminders("TODAY", LocalDate.now(configuredZoneId()));
        log.info("wechat activity reminder today scheduled summary={}", summary);
    }

    @Scheduled(cron = "${app.auth.wechat.subscribe.tomorrow-cron:0 0 18 * * ?}",
            zone = "${app.auth.wechat.subscribe.zone-id:Asia/Shanghai}")
    public void scheduledTomorrowReminder() {
        ReminderRunSummary summary = sendReminders("TOMORROW", LocalDate.now(configuredZoneId()).plusDays(1));
        log.info("wechat activity reminder tomorrow scheduled summary={}", summary);
    }

    public ReminderSubscriptionStatus currentStatus(Long userId) {
        AuthChannelProperties.Subscribe subscribe = subscribeConfig();
        String templateId = resolveTemplateId(null);
        Optional<WechatSubscriptionAuthorization> authorization = authorizationRepository.findByUserIdAndTemplateId(userId, templateId);
        ReminderSubscriptionStatus status = new ReminderSubscriptionStatus();
        status.setTemplateId(templateId);
        status.setEnabled(subscribe.isEnabled() && authorization.map(item -> item.getEnabledFlag() == 1).orElse(false));
        status.setAuthStatus(authorization.map(WechatSubscriptionAuthorization::getAuthStatus).orElse("UNKNOWN"));
        status.setRequestedAt(authorization.map(WechatSubscriptionAuthorization::getRequestedAt).orElse(null));
        status.setLastAcceptedAt(authorization.map(WechatSubscriptionAuthorization::getLastAcceptedAt).orElse(null));
        status.setLastRejectedAt(authorization.map(WechatSubscriptionAuthorization::getLastRejectedAt).orElse(null));
        status.setReminderScene(SCENE);
        status.setPage(subscribe.getPage());
        status.setWechatSubscribeEnabled(subscribe.isEnabled());
        return status;
    }

    @Transactional
    public ReminderSubscriptionStatus recordAuthorization(Long userId, SubscriptionAuthorizationCommand command) {
        String templateId = resolveTemplateId(command == null ? null : command.getTemplateId());
        String authStatus = normalizeAuthStatus(command == null ? null : command.getAuthStatus());
        LocalDateTime now = LocalDateTime.now();
        WechatIdentityBinding binding = resolveWechatIdentityBinding(userId);
        upsertUserAuthorization(userId, templateId, authStatus, command, binding, now);
        return currentStatus(userId);
    }

    @Transactional
    public BookingReminderSubscriptionStatus recordBookingAuthorization(Long userId, Long bookingId, SubscriptionAuthorizationCommand command) {
        String templateId = resolveTemplateId(command == null ? null : command.getTemplateId());
        String authStatus = normalizeAuthStatus(command == null ? null : command.getAuthStatus());
        LocalDateTime now = LocalDateTime.now(configuredZoneId());
        ActivityBooking booking = activityBookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BizException("预约记录不存在"));
        if (!"BOOKED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BizException("只有已预约状态可以开启活动提醒");
        }
        WechatIdentityBinding binding = resolveWechatIdentityBinding(userId);
        upsertUserAuthorization(userId, templateId, authStatus, command, binding, now);

        WechatBookingReminderPreference preference = bookingReminderPreferenceRepository.findByBookingId(bookingId)
                .orElseGet(WechatBookingReminderPreference::new);
        preference.setBookingId(booking.getId());
        preference.setUserId(userId);
        preference.setOccurrenceId(booking.getOccurrenceId());
        preference.setTemplateId(templateId);
        preference.setScene(SCENE);
        preference.setAuthStatus(authStatus);
        preference.setEnabledFlag(STATUS_ACCEPT.equals(authStatus) ? 1 : 0);
        preference.setOpenid(binding.openid());
        preference.setUnionid(binding.unionid());
        preference.setSource(trim(command == null ? null : command.getSource(), 64));
        preference.setRequestedAt(now);
        preference.setRawResult(trim(command == null ? null : command.getRawResult(), 1000));
        preference.setRemark(trim(command == null ? null : command.getRawResult(), 300));
        if (STATUS_ACCEPT.equals(authStatus)) {
            preference.setLastAcceptedAt(now);
        } else {
            preference.setLastRejectedAt(now);
            preference.setNotifiedAt(null);
        }
        WechatBookingReminderPreference saved = bookingReminderPreferenceRepository.save(preference);

        ProcessResult immediateResult = null;
        if (STATUS_ACCEPT.equals(authStatus) && shouldSendImmediatelyForToday(booking, now)) {
            String reminderType = "TODAY";
            LocalDate reminderDate = booking.getOccurrenceStartTime().toLocalDate();
            immediateResult = processBooking(reminderType, reminderDate, batchKey(reminderType, reminderDate), booking, subscribeConfig());
        }
        return toBookingReminderStatus(saved, immediateResult);
    }

    public ReminderRunSummary sendReminders(String reminderType, LocalDate reminderDate) {
        AuthChannelProperties.Subscribe subscribe = subscribeConfig();
        ReminderRunSummary summary = new ReminderRunSummary();
        summary.setReminderType(normalizeReminderType(reminderType));
        summary.setReminderDate(reminderDate);
        summary.setTemplateId(resolveTemplateId(null));
        if (!subscribe.isEnabled()) {
            summary.setSkippedReason("SUBSCRIBE_DISABLED");
            return summary;
        }
        if (!StringUtils.hasText(summary.getTemplateId())) {
            summary.setSkippedReason("TEMPLATE_ID_EMPTY");
            return summary;
        }

        String batchKey = batchKey(summary.getReminderType(), reminderDate);
        summary.setBatchKey(batchKey);
        String lockKey = "wechat:subscribe:activity-reminder:lock:" + batchKey;
        if (!tryLock(lockKey, Duration.ofMinutes(50))) {
            summary.setSkippedReason("LOCKED");
            return summary;
        }
        try {
            LocalDateTime start = reminderDate.atStartOfDay();
            LocalDateTime end = reminderDate.plusDays(1).atStartOfDay();
            List<ActivityBooking> bookings = activityBookingRepository
                    .findByBookingStatusInAndOccurrenceStartTimeGreaterThanEqualAndOccurrenceStartTimeLessThanOrderByUserIdAscOccurrenceStartTimeAsc(
                            REMINDABLE_BOOKING_STATUSES, start, end);
            Set<Long> userIds = bookings.stream().map(ActivityBooking::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
            summary.setCandidateUserCount(userIds.size());
            summary.setCandidateBookingCount(bookings.size());
            for (ActivityBooking booking : bookings) {
                ProcessResult result = processBooking(summary.getReminderType(), reminderDate, batchKey, booking, subscribe);
                summary.add(result);
            }
            return summary;
        } finally {
            stringRedisTemplate.delete(lockKey);
        }
    }

    private ProcessResult processBooking(String reminderType,
                                         LocalDate reminderDate,
                                         String batchKey,
                                         ActivityBooking booking,
                                         AuthChannelProperties.Subscribe subscribe) {
        String templateId = resolveTemplateId(null);
        Long bookingId = booking.getId();
        WechatSubscriptionSendLog logRecord = sendLogRepository.findByBatchKeyAndBookingIdAndTemplateId(batchKey, bookingId, templateId)
                .orElseGet(WechatSubscriptionSendLog::new);
        if (Objects.equals(logRecord.getSendStatus(), STATUS_SENT)) {
            return ProcessResult.duplicate();
        }
        applyLogBase(logRecord, reminderType, reminderDate, batchKey, booking, templateId);

        if (sendLogRepository.existsByBookingIdAndTemplateIdAndSendStatus(bookingId, templateId, STATUS_SENT)) {
            saveSkip(logRecord, "SKIPPED_ALREADY_SENT", "该预约已成功发送过微信提醒");
            return ProcessResult.duplicate();
        }

        if (!"BOOKED".equalsIgnoreCase(booking.getBookingStatus())) {
            saveSkip(logRecord, "SKIPPED_BOOKING_NOT_ACTIVE", "预约已取消或不再有效");
            return ProcessResult.skipped();
        }

        Optional<UserAccount> accountOpt = userAccountRepository.findById(booking.getUserId());
        if (accountOpt.isEmpty() || !isEligibleElder(accountOpt.get())) {
            saveSkip(logRecord, "SKIPPED_USER_NOT_ELIGIBLE", "用户未通过审核或账号不可用");
            return ProcessResult.skipped();
        }
        UserAccount account = accountOpt.get();
        logRecord.setUserName(trim(firstText(account.getRealName(), account.getDisplayName()), 64));
        logRecord.setUserMobile(trim(account.getMobile(), 20));

        Optional<WechatBookingReminderPreference> preferenceOpt = bookingReminderPreferenceRepository.findByBookingIdAndTemplateId(bookingId, templateId);
        if (preferenceOpt.isEmpty() || preferenceOpt.get().getEnabledFlag() != 1 || !STATUS_ACCEPT.equals(preferenceOpt.get().getAuthStatus())) {
            saveSkip(logRecord, "SKIPPED_NO_SUBSCRIPTION", "该预约未开启活动提醒订阅");
            return ProcessResult.skipped();
        }
        WechatBookingReminderPreference preference = preferenceOpt.get();
        if (preference.getNotifiedAt() != null) {
            saveSkip(logRecord, "SKIPPED_ALREADY_SENT", "该预约提醒已记录为发送完成");
            return ProcessResult.duplicate();
        }

        WechatIdentityBinding binding = resolveWechatIdentityBinding(booking.getUserId());
        String openid = firstText(preference.getOpenid(), binding.openid());
        logRecord.setOpenid(openid);
        logRecord.setUnionid(firstText(preference.getUnionid(), binding.unionid()));
        if (!StringUtils.hasText(openid)) {
            saveSkip(logRecord, "SKIPPED_NO_OPENID", "未找到可发送的微信 openid");
            return ProcessResult.skipped();
        }

        ReminderMessage message = buildMessage(booking);
        logRecord.setActivityTitle(message.getActivityTitle());
        logRecord.setVenueName(message.getVenueName());
        logRecord.setActivityTimeText(message.getTimeText());
        logRecord.setSummaryText(message.getRemark());

        Map<String, String> templateData = buildTemplateData(subscribe, message);
        logRecord.setSendStatus("PENDING");
        logRecord.setScheduledAt(LocalDateTime.now(configuredZoneId()));
        logRecord.setRetryCount(logRecord.getRetryCount() == null ? 1 : logRecord.getRetryCount() + 1);
        Map<String, Object> requestLog = new LinkedHashMap<>();
        requestLog.put("touser", openid);
        requestLog.put("templateId", templateId);
        requestLog.put("page", subscribe.getPage());
        requestLog.put("data", templateData);
        logRecord.setRequestPayload(logPayload(toJson(requestLog)));
        sendLogRepository.save(logRecord);
        try {
            WechatAuthService.SubscribeMessageSendResult sendResult = wechatAuthService.sendSubscribeMessage(
                    openid,
                    templateId,
                    subscribe.getPage(),
                    templateData,
                    subscribe.getMiniprogramState(),
                    subscribe.getLang()
            );
            logRecord.setResponsePayload(logPayload(sendResult.getRaw()));
            logRecord.setWechatErrcode(sendResult.getErrcode());
            logRecord.setWechatErrmsg(trim(sendResult.getErrmsg(), 300));
            logRecord.setWechatMsgId(trim(sendResult.getMsgid(), 128));
            if (sendResult.isSuccess()) {
                logRecord.setSendStatus(STATUS_SENT);
                logRecord.setSentAt(LocalDateTime.now(configuredZoneId()));
                sendLogRepository.save(logRecord);
                markBookingPreferenceNotified(preference);
                return ProcessResult.sent();
            }
            String status = classifyWechatError(sendResult.getErrcode());
            logRecord.setSendStatus(status);
            sendLogRepository.save(logRecord);
            if ("FAILED_NO_PERMISSION".equals(status)) {
                markBookingPreferenceRejected(preference, "微信返回未授权或订阅额度不足");
                authorizationRepository.findByUserIdAndTemplateId(booking.getUserId(), templateId)
                        .ifPresent(item -> markAuthorizationRejected(item, "微信返回未授权或订阅额度不足"));
            }
            return ProcessResult.failed();
        } catch (RuntimeException ex) {
            logRecord.setSendStatus("FAILED_EXCEPTION");
            logRecord.setWechatErrmsg(trim(ex.getMessage(), 300));
            sendLogRepository.save(logRecord);
            return ProcessResult.failed();
        }
    }

    private void applyLogBase(WechatSubscriptionSendLog logRecord,
                              String reminderType,
                              LocalDate reminderDate,
                              String batchKey,
                              ActivityBooking booking,
                              String templateId) {
        logRecord.setBatchKey(batchKey);
        logRecord.setReminderType(reminderType);
        logRecord.setReminderDate(reminderDate);
        logRecord.setUserId(booking.getUserId());
        logRecord.setBookingId(booking.getId());
        logRecord.setOccurrenceId(booking.getOccurrenceId());
        logRecord.setTemplateId(templateId);
        logRecord.setBookingCount(1);
        logRecord.setBookingIds(booking.getId() == null ? null : String.valueOf(booking.getId()));
        logRecord.setUserName(trim(booking.getUserName(), 64));
        logRecord.setUserMobile(trim(booking.getUserMobile(), 20));
    }

    private void saveSkip(WechatSubscriptionSendLog logRecord, String status, String reason) {
        logRecord.setSendStatus(status);
        logRecord.setWechatErrmsg(trim(reason, 300));
        logRecord.setScheduledAt(LocalDateTime.now(configuredZoneId()));
        sendLogRepository.save(logRecord);
    }

    private ReminderMessage buildMessage(ActivityBooking booking) {
        String startText = formatWechatTime(booking.getOccurrenceStartTime(), LocalDate.now(configuredZoneId()));
        ReminderMessage message = new ReminderMessage();
        message.setActivityTitle(truncateWechatThing(firstText(booking.getOccurrenceTitle(), "预约活动提醒")));
        message.setDateText(startText);
        message.setTimeText(startText);
        message.setVenueName(truncateWechatThing(firstText(booking.getVenueName(), "待定场地")));
        message.setRemark(truncateWechatThing("请提前到场签到"));
        message.setDetail(formatTimeRange(booking.getOccurrenceStartTime(), booking.getOccurrenceEndTime())
                + " " + firstText(booking.getOccurrenceTitle(), "预约活动")
                + " " + firstText(booking.getVenueName(), "待定场地"));
        return message;
    }

    private Map<String, String> buildTemplateData(AuthChannelProperties.Subscribe subscribe, ReminderMessage message) {
        Map<String, String> data = new LinkedHashMap<>();
        putTemplateValue(data, subscribe.getActivityField(), message.getActivityTitle());
        putTemplateValue(data, subscribe.getDateField(), message.getDateText());
        putTemplateValue(data, subscribe.getTimeField(), message.getTimeText());
        putTemplateValue(data, subscribe.getVenueField(), message.getVenueName());
        putTemplateValue(data, subscribe.getRemarkField(), message.getRemark());
        return data;
    }

    private void putTemplateValue(Map<String, String> data, String key, String value) {
        if (StringUtils.hasText(key) && StringUtils.hasText(value)) {
            data.put(key, value);
        }
    }

    private String classifyWechatError(Integer errcode) {
        if (errcode != null && errcode == 43101) {
            return "FAILED_NO_PERMISSION";
        }
        if (errcode != null && errcode == 40003) {
            return "FAILED_OPENID_INVALID";
        }
        return "FAILED_WECHAT_ERROR";
    }

    private void upsertUserAuthorization(Long userId,
                                         String templateId,
                                         String authStatus,
                                         SubscriptionAuthorizationCommand command,
                                         WechatIdentityBinding binding,
                                         LocalDateTime now) {
        WechatSubscriptionAuthorization authorization = authorizationRepository.findByUserIdAndTemplateId(userId, templateId)
                .orElseGet(WechatSubscriptionAuthorization::new);
        authorization.setUserId(userId);
        authorization.setTemplateId(templateId);
        authorization.setScene(SCENE);
        authorization.setAuthStatus(authStatus);
        authorization.setEnabledFlag(STATUS_ACCEPT.equals(authStatus) ? 1 : 0);
        authorization.setOpenid(binding.openid());
        authorization.setUnionid(binding.unionid());
        authorization.setSource(trim(command == null ? null : command.getSource(), 64));
        authorization.setRequestedAt(now);
        authorization.setRemark(trim(command == null ? null : command.getRawResult(), 300));
        if (STATUS_ACCEPT.equals(authStatus)) {
            authorization.setLastAcceptedAt(now);
        } else {
            authorization.setLastRejectedAt(now);
        }
        authorizationRepository.save(authorization);
    }

    private void markAuthorizationRejected(WechatSubscriptionAuthorization authorization, String reason) {
        authorization.setAuthStatus("REJECT");
        authorization.setEnabledFlag(0);
        authorization.setLastRejectedAt(LocalDateTime.now(configuredZoneId()));
        authorization.setRemark(trim(reason, 300));
        authorizationRepository.save(authorization);
    }

    private void markBookingPreferenceRejected(WechatBookingReminderPreference preference, String reason) {
        preference.setAuthStatus("REJECT");
        preference.setEnabledFlag(0);
        preference.setLastRejectedAt(LocalDateTime.now(configuredZoneId()));
        preference.setRemark(trim(reason, 300));
        bookingReminderPreferenceRepository.save(preference);
    }

    private void markBookingPreferenceNotified(WechatBookingReminderPreference preference) {
        preference.setNotifiedAt(LocalDateTime.now(configuredZoneId()));
        bookingReminderPreferenceRepository.save(preference);
    }

    private boolean shouldSendImmediatelyForToday(ActivityBooking booking, LocalDateTime now) {
        if (booking.getOccurrenceStartTime() == null) {
            return false;
        }
        return booking.getOccurrenceStartTime().toLocalDate().equals(now.toLocalDate())
                && !now.toLocalTime().isBefore(LocalTime.of(8, 30))
                && booking.getOccurrenceStartTime().isAfter(now);
    }

    private BookingReminderSubscriptionStatus toBookingReminderStatus(WechatBookingReminderPreference preference,
                                                                     ProcessResult immediateResult) {
        BookingReminderSubscriptionStatus status = new BookingReminderSubscriptionStatus();
        status.setBookingId(preference.getBookingId());
        status.setOccurrenceId(preference.getOccurrenceId());
        status.setTemplateId(preference.getTemplateId());
        status.setEnabled(preference.getEnabledFlag() != null && preference.getEnabledFlag() == 1);
        status.setAuthStatus(preference.getAuthStatus());
        status.setRequestedAt(preference.getRequestedAt());
        status.setLastAcceptedAt(preference.getLastAcceptedAt());
        status.setLastRejectedAt(preference.getLastRejectedAt());
        status.setNotifiedAt(preference.getNotifiedAt());
        status.setReminderScene(SCENE);
        status.setImmediateSendStatus(immediateResult == null ? null : immediateResult.name());
        return status;
    }

    private boolean isEligibleElder(UserAccount account) {
        return "ELDER".equalsIgnoreCase(account.getUserType())
                && "APPROVED".equalsIgnoreCase(account.getVerifyStatus())
                && "ENABLED".equalsIgnoreCase(account.getAccountStatus());
    }

    private WechatIdentityBinding resolveWechatIdentityBinding(Long userId) {
        List<UserAuthBinding> bindings = userAuthBindingRepository.findByUserIdAndBindingStatus(userId, "ACTIVE").stream()
                .filter(item -> "WECHAT".equalsIgnoreCase(item.getAuthType()))
                .sorted(Comparator.comparing((UserAuthBinding item) -> item.getIsPrimary() == null ? 0 : item.getIsPrimary()).reversed()
                        .thenComparing(UserAuthBinding::getId))
                .toList();
        String openid = bindings.stream()
                .filter(item -> item.getIsPrimary() != null && item.getIsPrimary() == 1)
                .map(UserAuthBinding::getAuthSubject)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(bindings.stream().map(UserAuthBinding::getAuthSubject).filter(StringUtils::hasText).findFirst().orElse(null));
        String unionid = bindings.stream()
                .filter(item -> item.getIsPrimary() == null || item.getIsPrimary() == 0)
                .map(UserAuthBinding::getAuthSubject)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(null);
        return new WechatIdentityBinding(openid, unionid);
    }

    private boolean tryLock(String key, Duration ttl) {
        Boolean success = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
        return Boolean.TRUE.equals(success);
    }

    private AuthChannelProperties.Subscribe subscribeConfig() {
        return authChannelProperties.getWechat().getSubscribe();
    }

    private ZoneId configuredZoneId() {
        String zoneId = subscribeConfig().getZoneId();
        if (!StringUtils.hasText(zoneId)) {
            return ZoneId.of("Asia/Shanghai");
        }
        return ZoneId.of(zoneId);
    }

    private String resolveTemplateId(String requestedTemplateId) {
        return trim(StringUtils.hasText(requestedTemplateId) ? requestedTemplateId : subscribeConfig().getTemplateId(), 128);
    }

    private String normalizeAuthStatus(String authStatus) {
        if (!StringUtils.hasText(authStatus)) {
            return "UNKNOWN";
        }
        String normalized = authStatus.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if ("ACCEPT".equals(normalized) || "REJECT".equals(normalized) || "BAN".equals(normalized)
                || "FILTER".equals(normalized) || "SYSTEM_ERROR".equals(normalized)) {
            return normalized;
        }
        return normalized.length() > 30 ? normalized.substring(0, 30) : normalized;
    }

    private String normalizeReminderType(String reminderType) {
        if ("TOMORROW".equalsIgnoreCase(reminderType)) {
            return "TOMORROW";
        }
        return "TODAY";
    }

    private String batchKey(String reminderType, LocalDate reminderDate) {
        return "ACTIVITY_" + normalizeReminderType(reminderType) + "_" + DATE_COMPACT.format(reminderDate);
    }

    private String formatTimeRange(LocalDateTime start, LocalDateTime end) {
        LocalTime startTime = start == null ? LocalTime.MIN : start.toLocalTime();
        LocalTime endTime = end == null ? startTime : end.toLocalTime();
        return TIME_TEXT.format(startTime) + "-" + TIME_TEXT.format(endTime);
    }

    private String formatWechatTime(LocalDateTime time, LocalDate fallbackDate) {
        LocalDateTime resolved = time == null ? fallbackDate.atStartOfDay() : time;
        return WECHAT_TIME_TEXT.format(resolved);
    }

    private String firstText(String first, String fallback) {
        return StringUtils.hasText(first) ? first : fallback;
    }

    private String truncateWechatThing(String value) {
        return trim(value, 20);
    }

    private String trim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= maxLength) {
            return trimmed;
        }
        return trimmed.substring(0, Math.max(maxLength - 1, 0)) + "…";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    private String logPayload(String value) {
        return trim(value, 240);
    }

    private record WechatIdentityBinding(String openid, String unionid) {
    }

    private enum ProcessResult {
        SENT,
        SKIPPED,
        FAILED,
        DUPLICATE;

        static ProcessResult sent() {
            return SENT;
        }

        static ProcessResult skipped() {
            return SKIPPED;
        }

        static ProcessResult failed() {
            return FAILED;
        }

        static ProcessResult duplicate() {
            return DUPLICATE;
        }
    }

    @Data
    public static class SubscriptionAuthorizationCommand {
        private String templateId;
        private String authStatus;
        private String source;
        private String rawResult;
    }

    @Data
    public static class ReminderSubscriptionStatus {
        private String templateId;
        private boolean enabled;
        private String authStatus;
        private LocalDateTime requestedAt;
        private LocalDateTime lastAcceptedAt;
        private LocalDateTime lastRejectedAt;
        private String reminderScene;
        private String page;
        private boolean wechatSubscribeEnabled;
    }

    @Data
    public static class BookingReminderSubscriptionStatus {
        private Long bookingId;
        private Long occurrenceId;
        private String templateId;
        private boolean enabled;
        private String authStatus;
        private LocalDateTime requestedAt;
        private LocalDateTime lastAcceptedAt;
        private LocalDateTime lastRejectedAt;
        private LocalDateTime notifiedAt;
        private String reminderScene;
        private String immediateSendStatus;
    }

    @Data
    public static class ReminderRunSummary {
        private String reminderType;
        private LocalDate reminderDate;
        private String batchKey;
        private String templateId;
        private int candidateUserCount;
        private int candidateBookingCount;
        private int sentCount;
        private int skippedCount;
        private int failedCount;
        private int duplicateCount;
        private String skippedReason;

        private void add(ProcessResult result) {
            switch (result) {
                case SENT -> sentCount++;
                case SKIPPED -> skippedCount++;
                case FAILED -> failedCount++;
                case DUPLICATE -> duplicateCount++;
            }
        }
    }

    @Data
    private static class ReminderMessage {
        private String activityTitle;
        private String dateText;
        private String timeText;
        private String venueName;
        private String remark;
        private String detail;
    }
}
