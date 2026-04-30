package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.model.LoginLog;
import com.olderadmin.repository.LoginLogRepository;
import com.olderadmin.security.RequirePermission;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.util.CsvExportUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/login-logs")
@RequiredArgsConstructor
public class LoginLogController {

    private final LoginLogRepository loginLogRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<PageResponse<LoginLog>> list(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(defaultValue = "") String keyword,
                                                    @RequestParam(defaultValue = "") String status) {
        List<LoginLog> filtered = loginLogRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getUsername(), keyword)
                        || contains(item.getRealName(), keyword)
                        || contains(item.getIp(), keyword))
                .filter(item -> status.isBlank() || status.equalsIgnoreCase(item.getLoginStatus()))
                .sorted(Comparator.comparing(LoginLog::getId).reversed())
                .toList();
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    @RequirePermission("LOGIN_LOG_EXPORT")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String keyword,
                                         @RequestParam(defaultValue = "") String status,
                                         HttpServletRequest httpServletRequest) {
        List<LoginLog> rows = loginLogRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getUsername(), keyword)
                        || contains(item.getRealName(), keyword)
                        || contains(item.getIp(), keyword))
                .filter(item -> status.isBlank() || status.equalsIgnoreCase(item.getLoginStatus()))
                .sorted(Comparator.comparing(LoginLog::getId).reversed())
                .toList();
        StringBuilder builder = new StringBuilder();
        builder.append("账号,姓名,状态,失败原因,IP,时间\n");
        for (LoginLog row : rows) {
            builder.append(CsvExportUtil.csvEscape(row.getUsername())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getRealName())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getLoginStatus())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getFailureReason())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getIp())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getCreatedAt())).append('\n');
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        java.util.List<String> filters = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            filters.add("keyword=" + keyword.trim());
        }
        if (status != null && !status.isBlank()) {
            filters.add("status=" + status.trim());
        }
        String extra = filters.isEmpty() ? "filters=none" : String.join(";", filters);
        operationLogService.save(operator, "登录日志", "导出登录日志", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("loginLogs", "export", null, extra));
        return CsvExportUtil.csvResponse("login-logs", builder.toString());
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<LoginLog> paginate(List<LoginLog> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<LoginLog> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<LoginLog>builder().records(records).total(source.size()).page(page).size(size).build();
    }
}
