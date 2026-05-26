package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.model.UserAccount;
import com.olderadmin.service.ActivityScheduleService;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.UserAccountAccessService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserCourseController {

    private final ActivityScheduleService activityScheduleService;
    private final UserAccountAccessService userAccountAccessService;
    private final OperationLogService operationLogService;

    @GetMapping("/course-plans")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<PageResponse<ActivityScheduleService.CoursePlanSummary>> coursePlans(
            @ModelAttribute ActivityScheduleService.CoursePlanQuery query) {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(activityScheduleService.listUserCoursePlans(account.getId(), query));
    }

    @GetMapping("/course-plans/{planId}")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.CoursePlanDetail> coursePlanDetail(@PathVariable Long planId) {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(activityScheduleService.getUserCoursePlanDetail(account.getId(), planId));
    }

    @PostMapping("/course-enrollments")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<ActivityScheduleService.CourseEnrollmentResult> createCourseEnrollment(
            @RequestBody ActivityScheduleService.CourseEnrollmentCommand command,
            HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);
        ActivityScheduleService.CourseEnrollmentResult result = activityScheduleService.createCourseEnrollment(account, command);
        operationLogService.save(account.getRealName(), "用户端课程报名", "提交课程报名", "SUCCESS", (String) null,
                operationLogService.buildDetail(result.getTitle() + "(" + result.getPlanId() + ")", "userCourse", null,
                        "bookedOccurrenceCount=" + result.getBookedOccurrenceCount()));
        return ApiResponse.ok(result);
    }

    @GetMapping("/course-enrollments")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<PageResponse<ActivityScheduleService.CourseEnrollmentSummary>> myCourseEnrollments(
            @ModelAttribute ActivityScheduleService.CourseEnrollmentQuery query) {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(activityScheduleService.listUserCourseEnrollments(account.getId(), query));
    }
}
