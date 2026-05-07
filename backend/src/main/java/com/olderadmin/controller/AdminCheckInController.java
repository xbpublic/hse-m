package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.dto.checkin.AdminCheckInScanRequest;
import com.olderadmin.dto.checkin.AdminIdentityCodeCheckInRequest;
import com.olderadmin.dto.checkin.AdminIdentityCodeScanRequest;
import com.olderadmin.dto.checkin.AdminManualCheckInRequest;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ApiIdempotencyService;
import com.olderadmin.service.CheckInService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
public class AdminCheckInController {

    private final CheckInService checkInService;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @PostMapping("/api/admin/check-in/scan")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CheckInService.CheckInResult> scan(
            @Valid @RequestBody AdminCheckInScanRequest request,
            HttpServletRequest httpServletRequest) {
        CheckInService.CheckInResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/check-in/scan",
                request.getClientRequestId(),
                request,
                CheckInService.CheckInResult.class,
                () -> checkInService.scan(request));
        saveLog("扫码签到", "活动签到扫码", httpServletRequest,
                "bookingId=" + result.getBookingId()
                        + ";occurrenceId=" + result.getOccurrenceId()
                        + ";ticketNo=" + result.getTicketNo()
                        + ";canCheckIn=" + result.isCanCheckIn()
                        + ";alreadyCheckedIn=" + result.isAlreadyCheckedIn());
        return ApiResponse.ok(result);
    }

    @PostMapping("/api/admin/identity-codes/scan")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CheckInService.IdentityCodeScanResult> scanIdentityCode(
            @Valid @RequestBody AdminIdentityCodeScanRequest request,
            HttpServletRequest httpServletRequest) {
        CheckInService.IdentityCodeScanResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/identity-codes/scan",
                request.getClientRequestId(),
                request,
                CheckInService.IdentityCodeScanResult.class,
                () -> checkInService.scanIdentityCode(request));
        saveLog("身份码解析", "身份码签到解析", httpServletRequest,
                "ticketNo=" + result.getTicketNo()
                        + ";userId=" + result.getUserId()
                        + ";candidateCount=" + result.getCandidateCount()
                        + ";nextAction=" + result.getNextAction()
                        + ";autoSelectedBookingId=" + result.getAutoSelectedBookingId());
        return ApiResponse.ok(result);
    }

    @PostMapping("/api/admin/identity-codes/check-in")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CheckInService.CheckInResult> checkInByIdentityCode(
            @Valid @RequestBody AdminIdentityCodeCheckInRequest request,
            HttpServletRequest httpServletRequest) {
        CheckInService.CheckInResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/identity-codes/check-in",
                request.getClientRequestId(),
                request,
                CheckInService.CheckInResult.class,
                () -> checkInService.checkInByIdentityCode(request));
        saveLog("身份码签到", "身份码确认签到", httpServletRequest,
                "bookingId=" + result.getBookingId()
                        + ";occurrenceId=" + result.getOccurrenceId()
                        + ";ticketNo=" + result.getTicketNo()
                        + ";checkInMethod=" + result.getCheckInMethod());
        return ApiResponse.ok(result);
    }

    @PatchMapping("/api/admin/activity-bookings/{bookingId}/check-in")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CheckInService.CheckInResult> manualCheckIn(
            @PathVariable Long bookingId,
            @Valid @RequestBody AdminManualCheckInRequest request,
            HttpServletRequest httpServletRequest) {
        CheckInService.CheckInResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "PATCH:/api/admin/activity-bookings/" + bookingId + "/check-in",
                request.getClientRequestId(),
                request,
                CheckInService.CheckInResult.class,
                () -> checkInService.manualCheckIn(bookingId, request));
        saveLog("手动签到", "活动预约手动签到", httpServletRequest,
                "bookingId=" + result.getBookingId()
                        + ";occurrenceId=" + result.getOccurrenceId()
                        + ";checkInMethod=" + result.getCheckInMethod());
        return ApiResponse.ok(result);
    }

    private void saveLog(String target,
                         String action,
                         HttpServletRequest httpServletRequest,
                         String extra) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "活动签到", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "adminCheckIn", null, extra));
    }
}
