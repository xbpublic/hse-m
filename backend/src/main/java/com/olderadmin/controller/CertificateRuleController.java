package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.CertificateRule;
import com.olderadmin.repository.CertificateRuleRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/certificate-rules")
@RequiredArgsConstructor
public class CertificateRuleController {

    private final CertificateRuleRepository certificateRuleRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<CertificateRule>> list() {
        return ApiResponse.ok(certificateRuleRepository.findAll(Sort.by(Sort.Direction.DESC, "id")));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CertificateRule> create(@RequestBody CertificateRule request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        CertificateRule saved = certificateRuleRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "证件规则", "新增证件规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "type=" + saved.getCertificateTypeName()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CertificateRule> update(@PathVariable Long id, @RequestBody CertificateRule request, HttpServletRequest httpServletRequest) {
        CertificateRule entity = certificateRuleRepository.findById(id).orElseThrow(() -> new BizException("证件规则不存在"));
        entity.setName(request.getName());
        entity.setCertificateTypeName(request.getCertificateTypeName());
        entity.setProcessingDays(request.getProcessingDays());
        entity.setNeedPhoto(request.getNeedPhoto());
        entity.setStatus(request.getStatus());
        entity.setMaterialRequirement(request.getMaterialRequirement());
        entity.setDescription(request.getDescription());
        CertificateRule saved = certificateRuleRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "证件规则", "更新证件规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        CertificateRule entity = certificateRuleRepository.findById(id).orElseThrow(() -> new BizException("证件规则不存在"));
        certificateRuleRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "证件规则", "删除证件规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }
}
