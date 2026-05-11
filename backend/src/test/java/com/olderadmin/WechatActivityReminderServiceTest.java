package com.olderadmin;

import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.repository.WechatSubscriptionSendLogRepository;
import com.olderadmin.service.WechatActivityReminderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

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

    @Test
    void sameUserSameReminderBatchShouldOnlySendOnce() {
        String unique = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        acceptReminderSubscription(elder.getId());
        createBooking(elder.getId(), 880001L, "太极晨练" + unique, reminderDate.atTime(9, 0), "booking-a-" + unique);
        createBooking(elder.getId(), 880002L, "健康课堂" + unique, reminderDate.atTime(14, 0), "booking-b-" + unique);

        WechatActivityReminderService.ReminderRunSummary first = reminderService.sendReminders("TODAY", reminderDate);

        assertEquals(1, first.getCandidateUserCount());
        assertEquals(2, first.getCandidateBookingCount());
        assertEquals(1, first.getSentCount());
        assertEquals(1, sendLogRepository.countByBatchKeyAndSendStatus(first.getBatchKey(), "SENT"));

        WechatActivityReminderService.ReminderRunSummary second = reminderService.sendReminders("TODAY", reminderDate);

        assertEquals(0, second.getSentCount());
        assertEquals(1, second.getDuplicateCount());
        assertEquals(1, sendLogRepository.countByBatchKeyAndSendStatus(first.getBatchKey(), "SENT"));
    }

    @Test
    void userWithoutSubscriptionShouldBeSkippedAndLogged() {
        String unique = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        LocalDate reminderDate = uniqueReminderDate();
        UserAccount elder = createApprovedWechatElder(unique);
        createBooking(elder.getId(), 880101L, "书画活动" + unique, reminderDate.atTime(10, 0), "booking-skip-" + unique);

        WechatActivityReminderService.ReminderRunSummary summary = reminderService.sendReminders("TOMORROW", reminderDate);

        assertEquals(1, summary.getCandidateUserCount());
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

    private void acceptReminderSubscription(Long userId) {
        WechatActivityReminderService.SubscriptionAuthorizationCommand command =
                new WechatActivityReminderService.SubscriptionAuthorizationCommand();
        command.setTemplateId("TEST_ACTIVITY_REMINDER_TEMPLATE");
        command.setAuthStatus("accept");
        command.setSource("test");
        command.setRawResult("{\"TEST_ACTIVITY_REMINDER_TEMPLATE\":\"accept\"}");
        WechatActivityReminderService.ReminderSubscriptionStatus status = reminderService.recordAuthorization(userId, command);
        assertTrue(status.isEnabled());
    }

    private void createBooking(Long userId, Long occurrenceId, String title, LocalDateTime startTime, String clientRequestId) {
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
        activityBookingRepository.saveAndFlush(booking);
    }

    private LocalDate uniqueReminderDate() {
        return LocalDate.of(2035, 1, 1).plusDays(Math.abs(UUID.randomUUID().hashCode()) % 3000);
    }
}
