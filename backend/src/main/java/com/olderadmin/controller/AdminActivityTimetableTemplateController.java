package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.dto.activity.ActivityTimetableTemplateQuery;
import com.olderadmin.dto.activity.ActivityTimetableTemplateRequest;
import com.olderadmin.service.ActivityTimetableTemplateService;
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
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
public class AdminActivityTimetableTemplateController {

    private final ActivityTimetableTemplateService timetableTemplateService;

    @GetMapping("/api/admin/activity-timetable-templates")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<ActivityTimetableTemplateService.TimetableTemplateView>> list(
            @Valid @ModelAttribute ActivityTimetableTemplateQuery query) {
        return ApiResponse.ok(timetableTemplateService.list(query));
    }

    @GetMapping("/api/admin/activity-timetable-templates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<ActivityTimetableTemplateService.TimetableTemplateView> detail(@PathVariable Long id) {
        return ApiResponse.ok(timetableTemplateService.detail(id));
    }

    @PostMapping("/api/admin/activity-timetable-templates")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityTimetableTemplateService.TimetableTemplateView> create(
            @Valid @RequestBody ActivityTimetableTemplateRequest request) {
        return ApiResponse.ok(timetableTemplateService.create(request));
    }

    @PutMapping("/api/admin/activity-timetable-templates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityTimetableTemplateService.TimetableTemplateView> update(
            @PathVariable Long id,
            @Valid @RequestBody ActivityTimetableTemplateRequest request) {
        return ApiResponse.ok(timetableTemplateService.update(id, request));
    }

    @DeleteMapping("/api/admin/activity-timetable-templates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<ActivityTimetableTemplateService.TimetableTemplateView> delete(@PathVariable Long id) {
        return ApiResponse.ok(timetableTemplateService.delete(id));
    }
}
