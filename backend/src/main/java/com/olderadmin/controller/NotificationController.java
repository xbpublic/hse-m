package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.model.Notification;
import com.olderadmin.repository.NotificationRepository;
import com.olderadmin.security.RequirePermission;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Notification>> list(@RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<Notification> records = notificationRepository.findAll(pageable);
        return ApiResponse.ok(PageResponse.from(records));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    @RequirePermission("NOTIFICATION_CREATE")
    public ApiResponse<Notification> create(@RequestBody Notification request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        request.setPublishTime(LocalDateTime.now());
        Notification saved = notificationRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "通知管理", "新增通知", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getTitle(), "list", null, "type=" + saved.getType()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @RequirePermission("NOTIFICATION_DELETE")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Notification notification = notificationRepository.findById(id).orElseThrow();
        notificationRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "通知管理", "删除通知", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(notification.getTitle(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }
}
