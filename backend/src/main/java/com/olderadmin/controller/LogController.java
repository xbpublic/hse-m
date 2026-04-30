package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.model.OperationLog;
import com.olderadmin.repository.OperationLogRepository;
import com.olderadmin.security.RequirePermission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/logs")
public class LogController {

    private final OperationLogRepository operationLogRepository;

    public LogController(OperationLogRepository operationLogRepository) {
        this.operationLogRepository = operationLogRepository;
    }

    @GetMapping("/operations")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    @RequirePermission("OPERATION_LOG_VIEW")
    public ApiResponse<PageResponse<OperationLog>> list(@RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<OperationLog> records = operationLogRepository.findAll(pageable);
        return ApiResponse.ok(PageResponse.from(records));
    }
}
