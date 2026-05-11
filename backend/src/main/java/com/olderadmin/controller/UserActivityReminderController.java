package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.model.UserAccount;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.UserAccountAccessService;
import com.olderadmin.service.WechatActivityReminderService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/activity-reminders")
@RequiredArgsConstructor
public class UserActivityReminderController {

    private final UserAccountAccessService userAccountAccessService;
    private final WechatActivityReminderService wechatActivityReminderService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping("/subscription")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<WechatActivityReminderService.ReminderSubscriptionStatus> subscriptionStatus() {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(wechatActivityReminderService.currentStatus(account.getId()));
    }

    @PostMapping("/subscription")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<WechatActivityReminderService.ReminderSubscriptionStatus> recordSubscription(
            @RequestBody SubscriptionRequest request,
            HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        WechatActivityReminderService.SubscriptionAuthorizationCommand command =
                new WechatActivityReminderService.SubscriptionAuthorizationCommand();
        command.setTemplateId(request.getTemplateId());
        command.setAuthStatus(request.getAuthStatus());
        command.setSource(request.getSource());
        command.setRawResult(request.getRawResult());
        WechatActivityReminderService.ReminderSubscriptionStatus status =
                wechatActivityReminderService.recordAuthorization(account.getId(), command);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = account.getRealName() == null ? String.valueOf(account.getId()) : account.getRealName();
        operationLogService.save(operator, "用户端活动提醒", "更新微信订阅授权", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(operator + "(" + account.getId() + ")", "activityReminderSubscription", null,
                        "templateId=" + status.getTemplateId() + ";authStatus=" + status.getAuthStatus()));
        return ApiResponse.ok(status);
    }

    @Data
    public static class SubscriptionRequest {
        private String templateId;
        private String authStatus;
        private String source;
        private String rawResult;
    }
}
