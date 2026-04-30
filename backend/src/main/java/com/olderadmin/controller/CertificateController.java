package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.AdminUser;
import com.olderadmin.model.CertificateApplication;
import com.olderadmin.model.CertificateType;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.CertificateTypeRepository;
import com.olderadmin.security.RequirePermission;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.util.CsvExportUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/certificates")
@RequiredArgsConstructor
public class CertificateController {

    private final CertificateTypeRepository certificateTypeRepository;
    private final CertificateApplicationRepository certificateApplicationRepository;
    private final AdminUserRepository adminUserRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping("/types")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<CertificateType>> typeList() {
        return ApiResponse.ok(certificateTypeRepository.findAll(Sort.by(Sort.Direction.DESC, "id")));
    }

    @PostMapping("/types")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CertificateType> createType(@RequestBody CertificateType request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        CertificateType saved = certificateTypeRepository.save(request);
        logCertificateTypeAction("新增证件类型", saved, httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PutMapping("/types/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CertificateType> updateType(@PathVariable Long id, @RequestBody CertificateType request, HttpServletRequest httpServletRequest) {
        CertificateType type = certificateTypeRepository.findById(id).orElseThrow(() -> new BizException("证件类型不存在"));
        type.setName(request.getName());
        type.setGuide(request.getGuide());
        type.setStatus(request.getStatus());
        CertificateType saved = certificateTypeRepository.save(type);
        logCertificateTypeAction("更新证件类型", saved, httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/types/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteType(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        CertificateType type = certificateTypeRepository.findById(id).orElseThrow(() -> new BizException("证件类型不存在"));
        certificateTypeRepository.deleteById(id);
        logCertificateTypeAction("删除证件类型", type, httpServletRequest);
        return ApiResponse.ok("删除成功", null);
    }

    @GetMapping("/applications")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<CertificateApplication>> appList(@RequestParam(defaultValue = "1") int page,
                                                                     @RequestParam(defaultValue = "10") int size,
                                                                     @RequestParam(defaultValue = "") String keyword,
                                                                     @RequestParam(defaultValue = "") String status) {
        List<CertificateApplication> enriched = enrichUserName(certificateApplicationRepository.findAll(Sort.by(Sort.Direction.DESC, "id"))).stream()
                .filter(item -> keyword.isBlank() || contains(item.getApplyContent(), keyword) || contains(item.getUserName(), keyword))
                .filter(item -> status.isBlank() || status.equalsIgnoreCase(item.getStatus()))
                .toList();
        return ApiResponse.ok(paginate(enriched, page, size));
    }

    @PostMapping("/applications")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<CertificateApplication> createApp(@RequestBody CertificateApplication request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        request.setStatus("PENDING");
        request.setReviewTime(null);
        CertificateApplication saved = certificateApplicationRepository.save(request);
        saved.setUserName(resolveUserName(saved.getUserId()));
        logCertificateApplicationAction("新增证件申请", saved, "list", null, httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PatchMapping("/applications/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<CertificateApplication> approve(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        CertificateApplication app = certificateApplicationRepository.findById(id).orElseThrow(() -> new BizException("申请记录不存在"));
        app.setStatus("APPROVED");
        app.setRejectReason(null);
        app.setReviewTime(LocalDateTime.now());
        CertificateApplication saved = certificateApplicationRepository.save(app);
        saved.setUserName(resolveUserName(saved.getUserId()));
        logCertificateApplicationAction("通过证件申请", saved, "detail", null, httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PatchMapping("/applications/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<CertificateApplication> reject(@PathVariable Long id, @RequestBody RejectRequest request, HttpServletRequest httpServletRequest) {
        CertificateApplication app = certificateApplicationRepository.findById(id).orElseThrow(() -> new BizException("申请记录不存在"));
        app.setStatus("REJECTED");
        app.setRejectReason(request.getReason());
        app.setReviewTime(LocalDateTime.now());
        CertificateApplication saved = certificateApplicationRepository.save(app);
        saved.setUserName(resolveUserName(saved.getUserId()));
        logCertificateApplicationAction("驳回证件申请", saved, "detail", request.getReason(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PostMapping("/applications/batch-approve")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Integer> batchApprove(@RequestBody BatchRequest request, HttpServletRequest httpServletRequest) {
        int updated = 0;
        for (Long id : request.getIds()) {
            CertificateApplication app = certificateApplicationRepository.findById(id).orElse(null);
            if (app == null || !"PENDING".equals(app.getStatus())) {
                continue;
            }
            app.setStatus("APPROVED");
            app.setRejectReason(null);
            app.setReviewTime(LocalDateTime.now());
            certificateApplicationRepository.save(app);
            updated++;
        }
        logBatchCertificateAction("批量通过证件申请", request.getIds(), updated, null, httpServletRequest);
        return ApiResponse.ok("批量通过完成", updated);
    }

    @PostMapping("/applications/batch-reject")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Integer> batchReject(@RequestBody RejectBatchRequest request, HttpServletRequest httpServletRequest) {
        int updated = 0;
        for (Long id : request.getIds()) {
            CertificateApplication app = certificateApplicationRepository.findById(id).orElse(null);
            if (app == null || !"PENDING".equals(app.getStatus())) {
                continue;
            }
            app.setStatus("REJECTED");
            app.setRejectReason(request.getReason());
            app.setReviewTime(LocalDateTime.now());
            certificateApplicationRepository.save(app);
            updated++;
        }
        logBatchCertificateAction("批量驳回证件申请", request.getIds(), updated, request.getReason(), httpServletRequest);
        return ApiResponse.ok("批量驳回完成", updated);
    }

    @GetMapping("/applications/export")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    @RequirePermission("CERTIFICATE_EXPORT")
    public ResponseEntity<byte[]> exportApplications(@RequestParam(defaultValue = "") String keyword,
                                                     @RequestParam(defaultValue = "") String status,
                                                     HttpServletRequest httpServletRequest) {
        List<CertificateApplication> rows = enrichUserName(certificateApplicationRepository.findAll()).stream()
                .filter(item -> keyword.isBlank() || contains(item.getApplyContent(), keyword) || contains(item.getUserName(), keyword))
                .filter(item -> status.isBlank() || status.equalsIgnoreCase(item.getStatus()))
                .sorted(Comparator.comparing(CertificateApplication::getId).reversed())
                .toList();
        StringBuilder builder = new StringBuilder();
        builder.append("ID,申请人,证件类型ID,申请内容,材料说明,状态,驳回原因,审核时间\n");
        for (CertificateApplication row : rows) {
            builder.append(CsvExportUtil.csvEscape(row.getId())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getUserName())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getCertificateTypeId())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getApplyContent())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getMaterials())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getStatus())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getRejectReason())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getReviewTime())).append('\n');
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        String extra = buildSimpleFilters(keyword, status);
        operationLogService.save(operator, "证件管理", "导出证件申请", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("certificateApplications", "export", null, extra));
        return CsvExportUtil.csvResponse("certificate-applications", builder.toString());
    }

    private String buildSimpleFilters(String keyword, String status) {
        List<String> filters = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            filters.add("keyword=" + keyword.trim());
        }
        if (status != null && !status.isBlank()) {
            filters.add("status=" + status.trim());
        }
        return filters.isEmpty() ? "filters=none" : String.join(";", filters);
    }

    private void logCertificateTypeAction(String action, CertificateType type, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "证件管理", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(type.getName() + "(" + type.getId() + ")", "list", null, "status=" + type.getStatus()));
    }

    private void logCertificateApplicationAction(String action,
                                                 CertificateApplication application,
                                                 String source,
                                                 String reason,
                                                 HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "证件管理", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(buildCertificateApplicationTarget(application), source, reason, buildCertificateApplicationExtra(application)));
    }

    private void logBatchCertificateAction(String action,
                                           List<Long> ids,
                                           int updated,
                                           String reason,
                                           HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        String extra = "updated=" + updated + ";requested=" + (ids == null ? 0 : ids.size());
        operationLogService.save(operator, "证件管理", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail("certificateApplications", "list", reason, extra));
    }

    private String buildCertificateApplicationTarget(CertificateApplication application) {
        return application.getUserName() + "(" + application.getId() + ")";
    }

    private String buildCertificateApplicationExtra(CertificateApplication application) {
        return "status=" + application.getStatus() + ";typeId=" + application.getCertificateTypeId();
    }

    private List<CertificateApplication> enrichUserName(List<CertificateApplication> records) {
        if (records.isEmpty()) {
            return records;
        }
        List<Long> userIds = records.stream().map(CertificateApplication::getUserId).distinct().toList();
        Map<Long, String> userNameMap = new HashMap<>();
        for (AdminUser user : adminUserRepository.findAllById(userIds)) {
            userNameMap.put(user.getId(), user.getRealName());
        }
        for (CertificateApplication record : records) {
            record.setUserName(userNameMap.getOrDefault(record.getUserId(), "未知用户"));
        }
        return records;
    }

    private String resolveUserName(Long userId) {
        if (userId == null) {
            return "未知用户";
        }
        return adminUserRepository.findById(userId).map(AdminUser::getRealName).orElse("未知用户");
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<CertificateApplication> paginate(List<CertificateApplication> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<CertificateApplication> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<CertificateApplication>builder().records(records).total(source.size()).page(page).size(size).build();
    }

    @Data
    public static class RejectRequest {
        private String reason;
    }

    @Data
    public static class BatchRequest {
        private List<Long> ids;
    }

    @Data
    public static class RejectBatchRequest {
        private List<Long> ids;
        private String reason;
    }
}
