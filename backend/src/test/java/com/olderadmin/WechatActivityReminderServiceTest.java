package com.olderadmin;

import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.repository.WechatSubscriptionSendLogRepository;
import com.olderadmin.service.WechatActivityReminderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "app.auth.wechat.mock-enabled=true",
        "app.auth.wechat.subscribe.enabled=true",
        "app.auth.wechat.subscribe.template-id=TEST_ACTIVITY_REMINDER_TEMPLATE"
})
class WechatActivityReminderServiceTest {

    @Autowired
    private WechatActivityReminderService reminderService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserAuthBindingRepository userAuthBindingRepository;

    @Autowired
    private ActivityBookingRepository activityBookingRepository;

    @Autowired
    private WechatSubscriptionSendLogRepository sendLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void ensureBookingLevelReminderSchema() {
        ensureColumn("wechat_subscription_send_log", "booking_id",
                "ALTER TABLE wechat_subscription_send_log ADD COLUMN booking_id BIGINT NULL AFTER user_id");
        ensureColumn("wechat_subscription_send_log", "occurrence_id",
                "ALTER TABLE wechat_subscription_send_log ADD COLUMN occurrence_id BIGINT NULL AFTER booking_id");
        dropIndexIfExists("wechat_subscription_send_log", "uk_wechat_sub_send_batch_user_template");
        ensureIndex("wechat_subscription_send_log", "uk_wechat_sub_send_batch_booking_template",
                "CREATE UNIQUE INDEX uk_wechat_sub_send_batch_booking_template ON wechat_subscription_send_log (batch_key, booking_id, template_id)");
        ensureIndex("wechat_subscription_send_log", "idx_wechat_sub_send_booking",
                "CREATE INDEX idx_wechat_sub_send_booking ON wechat_subscription_send_log (booking_id, send_status)");
    }

    @Test
    void sameUserMultipleBookingsShouldSendOneMessagePerBookingAndDeduplicateSameBatch() {
        String unique = unique();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        ActivityBooking bookingA = createBooking(elder.getId(), 880001L, "太极晨练" + unique, reminderDate.atTime(9, 0), "booking-a-" + unique);
        ActivityBooking bookingB = createBooking(elder.getId(), 880002L, "健康课堂" + unique, reminderDate.atTime(14, 0), "booking-b-" + unique);
        ActivityBooking bookingC = createBooking(elder.getId(), 880003L, "书画活动" + unique, reminderDate.atTime(16, 0), "booking-c-" + unique);
        acceptBookingReminderSubscription(elder.getId(), bookingA.getId());
        acceptBookingReminderSubscription(elder.getId(), bookingB.getId());
        acceptBookingReminderSubscription(elder.getId(), bookingC.getId());

        WechatActivityReminderService.ReminderRunSummary first = reminderService.sendReminders("TOMORROW", reminderDate);

        assertEquals(1, first.getCandidateUserCount());
        assertEquals(3, first.getCandidateBookingCount());
        assertEquals(3, first.getSentCount());
        assertEquals(3, sendLogRepository.countByBatchKeyAndSendStatus(first.getBatchKey(), "SENT"));

        WechatActivityReminderService.ReminderRunSummary second = reminderService.sendReminders("TOMORROW", reminderDate);

        assertEquals(0, second.getSentCount());
        assertEquals(3, second.getDuplicateCount());
        assertEquals(3, sendLogRepository.countByBatchKeyAndSendStatus(first.getBatchKey(), "SENT"));
    }

    @Test
    void bookingWithoutBookingLevelSubscriptionShouldBeSkippedAndLogged() {
        String unique = unique();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        createBooking(elder.getId(), 880101L, "书画活动" + unique, reminderDate.atTime(10, 0), "booking-skip-" + unique);

        WechatActivityReminderService.ReminderRunSummary summary = reminderService.sendReminders("TOMORROW", reminderDate);

        assertEquals(1, summary.getCandidateUserCount());
        assertEquals(1, summary.getCandidateBookingCount());
        assertEquals(0, summary.getSentCount());
        assertEquals(1, summary.getSkippedCount());
        assertEquals(1, sendLogRepository.countByBatchKeyAndSendStatus(summary.getBatchKey(), "SKIPPED_NO_SUBSCRIPTION"));
    }

    @Test
    void sentBookingShouldNotBeSentAgainInTodayBatch() {
        String unique = unique();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        ActivityBooking booking = createBooking(elder.getId(), 880201L, "瑜伽活动" + unique, reminderDate.atTime(9, 30), "booking-once-" + unique);
        acceptBookingReminderSubscription(elder.getId(), booking.getId());

        WechatActivityReminderService.ReminderRunSummary tomorrow = reminderService.sendReminders("TOMORROW", reminderDate);
        WechatActivityReminderService.ReminderRunSummary today = reminderService.sendReminders("TODAY", reminderDate);

        assertEquals(1, tomorrow.getSentCount());
        assertEquals(0, today.getSentCount());
        assertEquals(1, today.getDuplicateCount());
        assertTrue(sendLogRepository.existsByBookingIdAndTemplateIdAndSendStatus(booking.getId(), "TEST_ACTIVITY_REMINDER_TEMPLATE", "SENT"));
    }

    @Test
    void rejectedBookingSubscriptionShouldNotSend() {
        String unique = unique();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        ActivityBooking booking = createBooking(elder.getId(), 880301L, "舞蹈活动" + unique, reminderDate.atTime(15, 0), "booking-reject-" + unique);
        recordBookingReminderSubscription(elder.getId(), booking.getId(), "reject");

        WechatActivityReminderService.ReminderRunSummary summary = reminderService.sendReminders("TODAY", reminderDate);

        assertEquals(0, summary.getSentCount());
        assertEquals(1, summary.getSkippedCount());
        assertEquals(1, sendLogRepository.countByBatchKeyAndSendStatus(summary.getBatchKey(), "SKIPPED_NO_SUBSCRIPTION"));
    }

    private UserAccount createApprovedWechatElder(String unique) {
        UserAccount account = new UserAccount();
        account.setUserType("ELDER");
        account.setRoleCode("ELDER");
        account.setDisplayName("订阅测试" + unique);
        account.setRealName("订阅测试" + unique);
        account.setMobile("139" + (Math.abs(unique.hashCode()) + "00000000").substring(0, 8));
        account.setVerifyStatus("APPROVED");
        account.setAccountStatus("ENABLED");
        UserAccount saved = userAccountRepository.saveAndFlush(account);

        UserAuthBinding binding = new UserAuthBinding();
        binding.setUserId(saved.getId());
        binding.setAuthType("WECHAT");
        binding.setAuthSubject("openid_" + unique);
        binding.setIsPrimary(1);
        binding.setBindingStatus("ACTIVE");
        userAuthBindingRepository.saveAndFlush(binding);
        return saved;
    }

    private void acceptBookingReminderSubscription(Long userId, Long bookingId) {
        WechatActivityReminderService.BookingReminderSubscriptionStatus status =
                recordBookingReminderSubscription(userId, bookingId, "accept");
        assertTrue(status.isEnabled());
    }

    private WechatActivityReminderService.BookingReminderSubscriptionStatus recordBookingReminderSubscription(Long userId,
                                                                                                             Long bookingId,
                                                                                                             String authStatus) {
        WechatActivityReminderService.SubscriptionAuthorizationCommand command =
                new WechatActivityReminderService.SubscriptionAuthorizationCommand();
        command.setTemplateId("TEST_ACTIVITY_REMINDER_TEMPLATE");
        command.setAuthStatus(authStatus);
        command.setSource("test");
        command.setRawResult("{\"TEST_ACTIVITY_REMINDER_TEMPLATE\":\"" + authStatus + "\"}");
        return reminderService.recordBookingAuthorization(userId, bookingId, command);
    }

    private ActivityBooking createBooking(Long userId, Long occurrenceId, String title, LocalDateTime startTime, String clientRequestId) {
        ActivityBooking booking = new ActivityBooking();
        booking.setBookingNo("WB" + UUID.randomUUID().toString().replace("-", "").substring(0, 18).toUpperCase());
        booking.setOccurrenceId(occurrenceId);
        booking.setPlanId(990001L);
        booking.setTemplateId(990001L);
        booking.setVenueId(990001L);
        booking.setUserId(userId);
        booking.setUserName("订阅测试");
        booking.setUserMobile("13900000000");
        booking.setOccurrenceTitle(title);
        booking.setVenueName("活动室A");
        booking.setOccurrenceStartTime(startTime);
        booking.setOccurrenceEndTime(startTime.plusHours(1));
        booking.setSeatCount(1);
        booking.setBookingStatus("BOOKED");
        booking.setActiveBookingFlag(1);
        booking.setBookingSource("WECHAT");
        booking.setClientRequestId(clientRequestId);
        booking.setBookedAt(LocalDateTime.now());
        return activityBookingRepository.saveAndFlush(booking);
    }

    private LocalDate uniqueReminderDate() {
        return LocalDate.of(2035, 1, 1).plusDays(Math.abs(UUID.randomUUID().hashCode()) % 3000);
    }

    private String unique() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    private void ensureColumn(String tableName, String columnName, String ddl) {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from information_schema.columns
                where table_schema = database()
                  and table_name = ?
                  and column_name = ?
                """, Integer.class, tableName, columnName);
        if (count == null || count == 0) {
            jdbcTemplate.execute(ddl);
        }
    }

    private void dropIndexIfExists(String tableName, String indexName) {
        Integer count = indexCount(tableName, indexName);
        if (count != null && count > 0) {
            jdbcTemplate.execute("DROP INDEX " + indexName + " ON " + tableName);
        }
    }

    private void ensureIndex(String tableName, String indexName, String ddl) {
        Integer count = indexCount(tableName, indexName);
        if (count == null || count == 0) {
            jdbcTemplate.execute(ddl);
        }
    }

    private Integer indexCount(String tableName, String indexName) {
        return jdbcTemplate.queryForObject("""
                select count(distinct index_name)
                from information_schema.statistics
                where table_schema = database()
                  and table_name = ?
                  and index_name = ?
                """, Integer.class, tableName, indexName);
    }
}
