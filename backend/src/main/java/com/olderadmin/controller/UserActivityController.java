package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.dto.activity.UserActivityBookingQuery;
import com.olderadmin.dto.activity.UserActivityOccurrenceQuery;
import com.olderadmin.model.UserAccount;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ActivityScheduleService;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.QrCodeTicketService;
import com.olderadmin.service.UserAccountAccessService;
import com.olderadmin.service.WechatActivityReminderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserActivityController {

    private final ActivityScheduleService activityScheduleService;
    private final QrCodeTicketService qrCodeTicketService;
    private final UserAccountAccessService userAccountAccessService;
    private final WechatActivityReminderService wechatActivityReminderService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping("/activity-occurrences/week")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.UserWeekResponse> weeklyOccurrences(
            @RequestParam(required = false) String weekStart,
            @RequestParam(required = false) Long venueId,
            @RequestParam(defaultValue = "false") boolean onlyBookable,
            @RequestParam(defaultValue = "") String keyword) {
        UserAccount account = userAccountAccessService.currentAccount();
        LocalDate resolvedWeekStart = weekStart == null || weekStart.isBlank() ? LocalDate.now() : LocalDate.parse(weekStart);
        return ApiResponse.ok(activityScheduleService.userWeeklyOccurrences(account.getId(), resolvedWeekStart, venueId, onlyBookable, keyword));
    }

    @GetMapping("/activity-occurrences")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<PageResponse<ActivityScheduleService.UserOccurrenceItem>> listOccurrences(
            @Valid @ModelAttribute UserActivityOccurrenceQuery request) {
        UserAccount account = userAccountAccessService.currentAccount();
        ActivityScheduleService.UserOccurrenceQuery query = new ActivityScheduleService.UserOccurrenceQuery();
        query.setVenueId(request.getVenueId());
        query.setTemplateId(request.getTemplateId());
        query.setCategory(request.getCategory());
        query.setKeyword(request.getKeyword());
        query.setStartDate(request.getStartDate());
        query.setEndDate(request.getEndDate());
        query.setOnlyBookable(request.isOnlyBookable());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listUserOccurrences(account.getId(), query));
    }

    @GetMapping("/activity-occurrences/{occurrenceId}")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.ActivityOccurrenceDetail> occurrenceDetail(@PathVariable Long occurrenceId) {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(activityScheduleService.userOccurrenceDetail(account.getId(), occurrenceId));
    }

    @GetMapping("/activity-bookings")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<PageResponse<ActivityScheduleService.BookingSummary>> myBookings(
            @Valid @ModelAttribute UserActivityBookingQuery request) {
        UserAccount account = userAccountAccessService.currentAccount();
        ActivityScheduleService.BookingQuery query = new ActivityScheduleService.BookingQuery();
        query.setBookingStatus(request.getBookingStatus());
        query.setKeyword(request.getKeyword());
        query.setStartDate(request.getStartDate());
        query.setEndDate(request.getEndDate());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listUserBookings(account.getId(), query));
    }

    @GetMapping("/activity-bookings/{bookingId}")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.BookingDetail> myBookingDetail(@PathVariable Long bookingId) {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(activityScheduleService.getUserBookingDetail(account.getId(), bookingId));
    }

    @GetMapping("/activity-bookings/{bookingId}/booking-code")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<QrCodeTicketService.BookingCodeView> bookingCode(@PathVariable Long bookingId,
                                                                        HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        QrCodeTicketService.BookingCodeView result = qrCodeTicketService.getOrCreateBookingCode(account.getId(), bookingId);
        saveLog(account, "查看活动预约码", httpServletRequest,
                "bookingId=" + result.getBookingId() + ";ticketNo=" + result.getTicketNo() + ";reused=" + result.isReused());
        return ApiResponse.ok(result);
    }

    @GetMapping("/identity-codes/current")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<QrCodeTicketService.IdentityCodeView> currentIdentityCode(HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        QrCodeTicketService.IdentityCodeView result = qrCodeTicketService.getOrCreateIdentityCode(account);
        saveLog(account, "查看身份码", httpServletRequest,
                "ticketNo=" + result.getTicketNo() + ";reused=" + result.isReused());
        return ApiResponse.ok(result);
    }

    @PostMapping("/activity-bookings")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.BookingResult> createBooking(
            @RequestBody ActivityScheduleService.CreateBookingCommand command,
            HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        ActivityScheduleService.BookingResult result = activityScheduleService.createBooking(account, command);
        saveLog(account, "提交活动预约", httpServletRequest,
                "bookingId=" + result.getBookingId() + ";occurrenceId=" + result.getOccurrenceId() + ";status=" + result.getBookingStatus());
        return ApiResponse.ok(result);
    }

    @PostMapping("/activity-bookings/{bookingId}/reminder-subscription")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<WechatActivityReminderService.BookingReminderSubscriptionStatus> recordBookingReminderSubscription(
            @PathVariable Long bookingId,
            @RequestBody BookingReminderSubscriptionRequest request,
            HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        WechatActivityReminderService.SubscriptionAuthorizationCommand command =
                new WechatActivityReminderService.SubscriptionAuthorizationCommand();
        command.setTemplateId(request.getTemplateId());
        command.setAuthStatus(request.getAuthStatus());
        command.setSource(request.getSource());
        command.setRawResult(request.getRawResult());
        WechatActivityReminderService.BookingReminderSubscriptionStatus status =
                wechatActivityReminderService.recordBookingAuthorization(account.getId(), bookingId, command);
        saveLog(account, "更新预约活动提醒", httpServletRequest,
                "bookingId=" + bookingId + ";templateId=" + status.getTemplateId() + ";authStatus=" + status.getAuthStatus()
                        + ";immediateSendStatus=" + status.getImmediateSendStatus());
        return ApiResponse.ok(status);
    }

    @PatchMapping("/activity-bookings/{bookingId}/cancel")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.BookingSummary> cancelBooking(
            @PathVariable Long bookingId,
            @RequestBody ActivityScheduleService.CancelBookingCommand command,
            HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        ActivityScheduleService.BookingSummary result = activityScheduleService.cancelBooking(account, bookingId, command);
        saveLog(account, "取消活动预约", httpServletRequest,
                "bookingId=" + result.getBookingId() + ";occurrenceId=" + result.getOccurrenceId());
        return ApiResponse.ok(result);
    }

    private void saveLog(UserAccount account,
                         String action,
                         HttpServletRequest httpServletRequest,
                         String extra) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = account.getRealName() != null ? account.getRealName()
                : (SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName());
        operationLogService.save(operator, "用户端活动预约", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(operator + "(" + account.getId() + ")", "userActivity", null, extra));
    }

    @Data
    public static class BookingReminderSubscriptionRequest {
        private String templateId;
        private String authStatus;
        private String source;
        private String rawResult;
    }
}
