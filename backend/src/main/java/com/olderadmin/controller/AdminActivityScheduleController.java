package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.dto.activity.ActivityPlanConflictCheckRequest;
import com.olderadmin.dto.activity.ActivityPlanOneOffRequest;
import com.olderadmin.dto.activity.ActivityPlanPublishRequest;
import com.olderadmin.dto.activity.ActivityPlanQuery;
import com.olderadmin.dto.activity.ActivityPlanRecurringRequest;
import com.olderadmin.dto.activity.ActivityPlanStatusChangeRequest;
import com.olderadmin.dto.activity.ActivityOccurrenceBookingQuery;
import com.olderadmin.dto.activity.ActivityOccurrenceCancelRequest;
import com.olderadmin.dto.activity.ActivityOccurrenceQuery;
import com.olderadmin.dto.activity.ActivityOccurrenceReplaceRequest;
import com.olderadmin.dto.activity.ActivityOccurrenceRescheduleRequest;
import com.olderadmin.dto.activity.ActivityTemplateQuery;
import com.olderadmin.model.ActivityTemplate;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ActivityScheduleService;
import com.olderadmin.service.ApiIdempotencyService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Validated
@RestController
@RequiredArgsConstructor
public class AdminActivityScheduleController {

    private final ActivityScheduleService activityScheduleService;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping("/api/admin/activity-templates")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityTemplate>> listTemplates(
            @Valid @ModelAttribute ActivityTemplateQuery request) {
        return ApiResponse.ok(activityScheduleService.listTemplates(request));
    }

    @PostMapping("/api/admin/activity-templates")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityTemplate> createTemplate(@RequestBody ActivityScheduleService.TemplateCommand command,
                                                        HttpServletRequest httpServletRequest) {
        ActivityTemplate saved = activityScheduleService.createTemplate(command);
        saveLog("活动编排", "新增活动模板", saved.getName(), httpServletRequest,
                "templateCode=" + saved.getTemplateCode());
        return ApiResponse.ok(saved);
    }

    @PutMapping("/api/admin/activity-templates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityTemplate> updateTemplate(@PathVariable Long id,
                                                        @RequestBody ActivityScheduleService.TemplateCommand command,
                                                        HttpServletRequest httpServletRequest) {
        ActivityTemplate saved = activityScheduleService.updateTemplate(id, command);
        saveLog("活动编排", "更新活动模板", saved.getName(), httpServletRequest,
                "id=" + saved.getId() + ";templateCode=" + saved.getTemplateCode());
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/api/admin/activity-templates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Void> deleteTemplate(@PathVariable Long id,
                                            HttpServletRequest httpServletRequest) {
        ActivityTemplate deleted = activityScheduleService.deleteTemplate(id);
        saveLog("活动编排", "删除活动模板", deleted.getName(), httpServletRequest,
                "id=" + deleted.getId() + ";templateCode=" + deleted.getTemplateCode());
        return ApiResponse.ok("删除成功", null);
    }

    @PostMapping("/api/admin/activity-plans/conflict-check")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<ActivityScheduleService.ConflictCheckResult> conflictCheck(
            @Valid @RequestBody ActivityPlanConflictCheckRequest request) {
        return ApiResponse.ok(activityScheduleService.conflictCheck(toConflictCheckCommand(request)));
    }

    @PostMapping("/api/admin/activity-plans/one-off")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.PlanCreateResult> createOneOff(
            @Valid @RequestBody ActivityPlanOneOffRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.OneOffPlanCommand command = toOneOffCommand(request);
        ActivityScheduleService.PlanCreateResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/activity-plans/one-off",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.PlanCreateResult.class,
                () -> activityScheduleService.createOneOff(command));
        saveLog("活动编排", "新增单次活动编排", result.getPlanCode(), httpServletRequest,
                "planId=" + result.getPlanId() + ";generatedCount=" + result.getGeneratedCount());
        return ApiResponse.ok(result);
    }

    @PostMapping("/api/admin/activity-plans/recurring")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.PlanCreateResult> createRecurring(
            @Valid @RequestBody ActivityPlanRecurringRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.RecurringPlanCommand command = toRecurringCommand(request);
        ActivityScheduleService.PlanCreateResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/activity-plans/recurring",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.PlanCreateResult.class,
                () -> activityScheduleService.createRecurring(command));
        saveLog("活动编排", "新增长期课程编排", result.getPlanCode(), httpServletRequest,
                "planId=" + result.getPlanId() + ";generatedCount=" + result.getGeneratedCount() + ";skippedCount=" + result.getSkippedCount());
        return ApiResponse.ok(result);
    }

    @GetMapping("/api/admin/activity-plans")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityScheduleService.ActivityPlanSummary>> listPlans(
            @Valid @ModelAttribute ActivityPlanQuery request) {
        ActivityScheduleService.PlanQuery query = new ActivityScheduleService.PlanQuery();
        query.setKeyword(request.getKeyword());
        query.setPlanType(request.getPlanType());
        query.setTemplateId(request.getTemplateId());
        query.setVenueId(request.getVenueId());
        query.setPlanStatus(request.getPlanStatus());
        query.setPublishStatus(request.getPublishStatus());
        query.setStartDate(request.getStartDate());
        query.setEndDate(request.getEndDate());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listPlans(query));
    }

    @GetMapping("/api/admin/activity-plans/{planId}")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<ActivityScheduleService.ActivityPlanDetail> planDetail(@PathVariable Long planId) {
        return ApiResponse.ok(activityScheduleService.getPlanDetail(planId));
    }

    @PatchMapping("/api/admin/activity-plans/{planId}/publish")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.PlanMutationResult> publishPlan(
            @PathVariable Long planId,
            @Valid @RequestBody ActivityPlanPublishRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.PublishPlanCommand command = toPublishCommand(request);
        ActivityScheduleService.PlanMutationResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "PATCH:/api/admin/activity-plans/" + planId + "/publish",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.PlanMutationResult.class,
                () -> activityScheduleService.updatePlanPublishStatus(planId, command));
        saveLog("活动编排", "计划发布状态变更", result.getPlanCode(), httpServletRequest,
                "planId=" + result.getPlanId()
                        + ";previousPublishStatus=" + result.getPreviousPublishStatus()
                        + ";publishStatus=" + result.getPublishStatus()
                        + ";planStatus=" + result.getPlanStatus()
                        + ";transitionApplied=" + result.getTransitionApplied()
                        + ";affectedOccurrenceCount=" + result.getAffectedOccurrenceCount());
        return ApiResponse.ok(result);
    }

    @PatchMapping("/api/admin/activity-plans/{planId}/status")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.PlanMutationResult> changePlanStatus(
            @PathVariable Long planId,
            @Valid @RequestBody ActivityPlanStatusChangeRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.ChangePlanStatusCommand command = toStatusChangeCommand(request);
        ActivityScheduleService.PlanMutationResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "PATCH:/api/admin/activity-plans/" + planId + "/status",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.PlanMutationResult.class,
                () -> activityScheduleService.updatePlanStatus(planId, command));
        saveLog("活动编排", "计划状态变更", result.getPlanCode(), httpServletRequest,
                "planId=" + result.getPlanId()
                        + ";previousPlanStatus=" + result.getPreviousPlanStatus()
                        + ";planStatus=" + result.getPlanStatus()
                        + ";publishStatus=" + result.getPublishStatus()
                        + ";transitionApplied=" + result.getTransitionApplied()
                        + ";affectedOccurrenceCount=" + result.getAffectedOccurrenceCount());
        return ApiResponse.ok(result);
    }

    @GetMapping("/api/admin/activity-occurrences/timetable/week")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<ActivityScheduleService.WeeklyTimetableResponse> weeklyTimetable(
            @RequestParam String weekStart,
            @RequestParam(required = false) Long venueId,
            @RequestParam(defaultValue = "false") boolean includeCancelled) {
        return ApiResponse.ok(activityScheduleService.adminWeeklyTimetable(LocalDate.parse(weekStart), venueId, includeCancelled));
    }

    @GetMapping("/api/admin/activity-occurrences")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityScheduleService.ActivityOccurrenceSummary>> listOccurrences(
            @Valid @ModelAttribute ActivityOccurrenceQuery request) {
        ActivityScheduleService.OccurrenceQuery query = new ActivityScheduleService.OccurrenceQuery();
        query.setPlanId(request.getPlanId());
        query.setTemplateId(request.getTemplateId());
        query.setVenueId(request.getVenueId());
        query.setStatus(request.getStatus());
        query.setStartDate(request.getStartDate());
        query.setEndDate(request.getEndDate());
        query.setKeyword(request.getKeyword());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listOccurrences(query));
    }

    @GetMapping("/api/admin/activity-occurrences/{occurrenceId}")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<ActivityScheduleService.ActivityOccurrenceDetail> occurrenceDetail(@PathVariable Long occurrenceId) {
        return ApiResponse.ok(activityScheduleService.getOccurrenceDetail(occurrenceId));
    }

    @PatchMapping("/api/admin/activity-occurrences/{occurrenceId}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.OccurrenceCancelResult> cancelOccurrence(
            @PathVariable Long occurrenceId,
            @Valid @RequestBody ActivityOccurrenceCancelRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.CancelOccurrenceCommand command = toCancelOccurrenceCommand(request);
        ActivityScheduleService.OccurrenceCancelResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "PATCH:/api/admin/activity-occurrences/" + occurrenceId + "/cancel",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.OccurrenceCancelResult.class,
                () -> activityScheduleService.cancelOccurrence(occurrenceId, command));
        saveLog("活动编排", "取消活动场次", result.getOccurrenceCode(), httpServletRequest,
                "occurrenceId=" + result.getOccurrenceId()
                        + ";previousOccurrenceStatus=" + result.getPreviousOccurrenceStatus()
                        + ";occurrenceStatus=" + result.getOccurrenceStatus()
                        + ";affectedBookingCount=" + result.getAffectedBookingCount()
                        + ";transitionApplied=" + result.getTransitionApplied());
        return ApiResponse.ok(result);
    }

    @PatchMapping("/api/admin/activity-occurrences/{occurrenceId}/reschedule")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.OccurrenceRescheduleResult> rescheduleOccurrence(
            @PathVariable Long occurrenceId,
            @Valid @RequestBody ActivityOccurrenceRescheduleRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.RescheduleOccurrenceCommand command = toRescheduleOccurrenceCommand(request);
        ActivityScheduleService.OccurrenceRescheduleResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "PATCH:/api/admin/activity-occurrences/" + occurrenceId + "/reschedule",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.OccurrenceRescheduleResult.class,
                () -> activityScheduleService.rescheduleOccurrence(occurrenceId, command));
        saveLog("活动编排", "改期活动场次", result.getOccurrenceCode(), httpServletRequest,
                "occurrenceId=" + result.getOccurrenceId()
                        + ";previousVenueId=" + result.getPreviousVenueId()
                        + ";newVenueId=" + result.getNewVenueId()
                        + ";migratedBookingCount=" + result.getMigratedBookingCount()
                        + ";transitionApplied=" + result.getTransitionApplied());
        return ApiResponse.ok(result);
    }

    @PostMapping("/api/admin/activity-occurrences/{occurrenceId}/replace")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityScheduleService.OccurrenceReplaceResult> replaceOccurrence(
            @PathVariable Long occurrenceId,
            @Valid @RequestBody ActivityOccurrenceReplaceRequest request,
            HttpServletRequest httpServletRequest) {
        ActivityScheduleService.ReplaceOccurrenceCommand command = toReplaceOccurrenceCommand(request);
        ActivityScheduleService.OccurrenceReplaceResult result = apiIdempotencyService.execute(
                httpServletRequest,
                "POST:/api/admin/activity-occurrences/" + occurrenceId + "/replace",
                command.getClientRequestId(),
                command,
                ActivityScheduleService.OccurrenceReplaceResult.class,
                () -> activityScheduleService.replaceOccurrence(occurrenceId, command));
        saveLog("活动编排", "替换活动场次", result.getOldOccurrenceCode(), httpServletRequest,
                "oldOccurrenceId=" + result.getOldOccurrenceId()
                        + ";newOccurrenceId=" + result.getNewOccurrenceId()
                        + ";oldOccurrenceStatus=" + result.getOldOccurrenceStatus()
                        + ";newOccurrenceStatus=" + result.getNewOccurrenceStatus()
                        + ";migratedBookingCount=" + result.getMigratedBookingCount()
                        + ";transitionApplied=" + result.getTransitionApplied());
        return ApiResponse.ok(result);
    }

    @GetMapping("/api/admin/activity-occurrences/{occurrenceId}/bookings")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityScheduleService.BookingSummary>> occurrenceBookings(
            @PathVariable Long occurrenceId,
            @Valid @ModelAttribute ActivityOccurrenceBookingQuery request) {
        ActivityScheduleService.BookingQuery query = new ActivityScheduleService.BookingQuery();
        query.setBookingStatus(request.getBookingStatus());
        query.setKeyword(request.getKeyword());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listOccurrenceBookings(occurrenceId, query));
    }

    private void saveLog(String module,
                         String action,
                         String target,
                         HttpServletRequest httpServletRequest,
                         String extra) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, module, action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "adminActivity", null, extra));
    }

    private ActivityScheduleService.ConflictCheckCommand toConflictCheckCommand(ActivityPlanConflictCheckRequest request) {
        ActivityScheduleService.ConflictCheckCommand command = new ActivityScheduleService.ConflictCheckCommand();
        command.setMode(request.getMode());
        command.setTemplateId(request.getTemplateId());
        command.setTitle(request.getTitle());
        command.setVenueId(request.getVenueId());
        command.setTimetableTemplateId(request.getTimetableTemplateId());
        command.setTimetableSlotId(request.getTimetableSlotId());
        command.setStartTime(request.getStartTime());
        command.setEndTime(request.getEndTime());
        command.setStartDate(request.getStartDate());
        command.setEndDate(request.getEndDate());
        command.setStartClock(request.getStartClock());
        command.setEndClock(request.getEndClock());
        command.setDaysOfWeek(request.getDaysOfWeek());
        command.setInstructorName(request.getInstructorName());
        return command;
    }

    private ActivityScheduleService.OneOffPlanCommand toOneOffCommand(ActivityPlanOneOffRequest request) {
        ActivityScheduleService.OneOffPlanCommand command = new ActivityScheduleService.OneOffPlanCommand();
        command.setTemplateId(request.getTemplateId());
        command.setBookingRuleId(request.getBookingRuleId());
        command.setTitle(request.getTitle());
        command.setVenueId(request.getVenueId());
        command.setStartTime(request.getStartTime());
        command.setEndTime(request.getEndTime());
        command.setCapacityTotal(request.getCapacityTotal());
        command.setAllowWaiting(request.getAllowWaiting());
        command.setBookingOpenMinutesBefore(request.getBookingOpenMinutesBefore());
        command.setBookingCloseMinutesBefore(request.getBookingCloseMinutesBefore());
        command.setCancelDeadlineMinutesBefore(request.getCancelDeadlineMinutesBefore());
        command.setPublishStatus(request.getPublishStatus());
        command.setInstructorName(request.getInstructorName());
        command.setOrganizerName(request.getOrganizerName());
        command.setNotice(request.getNotice());
        command.setRemark(request.getRemark());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.RecurringPlanCommand toRecurringCommand(ActivityPlanRecurringRequest request) {
        ActivityScheduleService.RecurringPlanCommand command = new ActivityScheduleService.RecurringPlanCommand();
        command.setTemplateId(request.getTemplateId());
        command.setBookingRuleId(request.getBookingRuleId());
        command.setTitle(request.getTitle());
        command.setVenueId(request.getVenueId());
        command.setTimetableTemplateId(request.getTimetableTemplateId());
        command.setTimetableSlotId(request.getTimetableSlotId());
        command.setStartDate(request.getStartDate());
        command.setEndDate(request.getEndDate());
        command.setStartClock(request.getStartClock());
        command.setEndClock(request.getEndClock());
        command.setDaysOfWeek(request.getDaysOfWeek());
        command.setCapacityTotal(request.getCapacityTotal());
        command.setAllowWaiting(request.getAllowWaiting());
        command.setBookingOpenMinutesBefore(request.getBookingOpenMinutesBefore());
        command.setBookingCloseMinutesBefore(request.getBookingCloseMinutesBefore());
        command.setCancelDeadlineMinutesBefore(request.getCancelDeadlineMinutesBefore());
        command.setPublishStatus(request.getPublishStatus());
        command.setInstructorName(request.getInstructorName());
        command.setOrganizerName(request.getOrganizerName());
        command.setNotice(request.getNotice());
        command.setRemark(request.getRemark());
        command.setSkipConflicts(request.getSkipConflicts());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.PublishPlanCommand toPublishCommand(ActivityPlanPublishRequest request) {
        ActivityScheduleService.PublishPlanCommand command = new ActivityScheduleService.PublishPlanCommand();
        command.setPublishStatus(request.getPublishStatus());
        command.setRemark(request.getRemark());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.ChangePlanStatusCommand toStatusChangeCommand(ActivityPlanStatusChangeRequest request) {
        ActivityScheduleService.ChangePlanStatusCommand command = new ActivityScheduleService.ChangePlanStatusCommand();
        command.setPlanStatus(request.getPlanStatus());
        command.setRemark(request.getRemark());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.CancelOccurrenceCommand toCancelOccurrenceCommand(ActivityOccurrenceCancelRequest request) {
        ActivityScheduleService.CancelOccurrenceCommand command = new ActivityScheduleService.CancelOccurrenceCommand();
        command.setCancelReason(request.getCancelReason());
        command.setNotifyUsers(request.getNotifyUsers());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.RescheduleOccurrenceCommand toRescheduleOccurrenceCommand(ActivityOccurrenceRescheduleRequest request) {
        ActivityScheduleService.RescheduleOccurrenceCommand command = new ActivityScheduleService.RescheduleOccurrenceCommand();
        command.setNewVenueId(request.getNewVenueId());
        command.setNewStartTime(request.getNewStartTime());
        command.setNewEndTime(request.getNewEndTime());
        command.setReason(request.getReason());
        command.setNotifyUsers(request.getNotifyUsers());
        command.setClientRequestId(request.getClientRequestId());
        return command;
    }

    private ActivityScheduleService.ReplaceOccurrenceCommand toReplaceOccurrenceCommand(ActivityOccurrenceReplaceRequest request) {
        ActivityScheduleService.ReplaceOccurrenceCommand command = new ActivityScheduleService.ReplaceOccurrenceCommand();
        command.setReplacementMode(request.getReplacementMode());
        command.setReason(request.getReason());
        command.setNotifyUsers(request.getNotifyUsers());
        command.setClientRequestId(request.getClientRequestId());
        ActivityScheduleService.ReplaceOccurrencePayload payload = new ActivityScheduleService.ReplaceOccurrencePayload();
        payload.setTemplateId(request.getNewOccurrence().getTemplateId());
        payload.setTitle(request.getNewOccurrence().getTitle());
        payload.setVenueId(request.getNewOccurrence().getVenueId());
        payload.setStartTime(request.getNewOccurrence().getStartTime());
        payload.setEndTime(request.getNewOccurrence().getEndTime());
        payload.setCapacityTotal(request.getNewOccurrence().getCapacityTotal());
        command.setNewOccurrence(payload);
        return command;
    }
}
