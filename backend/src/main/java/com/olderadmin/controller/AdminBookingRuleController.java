package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.dto.activity.ActivityBookingRuleQuery;
import com.olderadmin.dto.activity.ActivityBookingRuleRequest;
import com.olderadmin.model.ActivityBookingRule;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ActivityBookingRuleService;
import com.olderadmin.service.ApiIdempotencyService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/admin/booking-rules")
@RequiredArgsConstructor
public class AdminBookingRuleController {

    private final ActivityBookingRuleService activityBookingRuleService;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityBookingRule>> list(@Valid @ModelAttribute ActivityBookingRuleQuery query) {
        return ApiResponse.ok(activityBookingRuleService.list(query));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityBookingRule> create(@Valid @RequestBody ActivityBookingRuleRequest request,
                                                   HttpServletRequest httpServletRequest) {
        ActivityBookingRule saved = apiIdempotencyService.executeCreate(
                httpServletRequest,
                "POST:/api/admin/booking-rules",
                request,
                "ACTIVITY_BOOKING_RULE",
                id -> activityBookingRuleService.listById(id),
                () -> activityBookingRuleService.create(request));
        log("新增预约规则", saved.getRuleName(), "id=" + saved.getId(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityBookingRule> update(@PathVariable Long id,
                                                   @Valid @RequestBody ActivityBookingRuleRequest request,
                                                   HttpServletRequest httpServletRequest) {
        ActivityBookingRule saved = activityBookingRuleService.update(id, request);
        log("更新预约规则", saved.getRuleName(), "id=" + saved.getId(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        ActivityBookingRule deleted = activityBookingRuleService.delete(id);
        log("删除预约规则", deleted.getRuleName(), "id=" + deleted.getId(), httpServletRequest);
        return ApiResponse.ok("删除成功", null);
    }

    private void log(String action,
                     String target,
                     String extra,
                     HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "活动预约规则", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "adminBookingRule", null, extra));
    }
}
