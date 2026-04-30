package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.DataDictionary;
import com.olderadmin.repository.DataDictionaryRepository;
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

import java.util.List;

@RestController
@RequestMapping("/api/dictionaries")
@RequiredArgsConstructor
public class DataDictionaryController {

    private final DataDictionaryRepository dataDictionaryRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<DataDictionary>> list(@RequestParam(defaultValue = "") String typeCode,
                                                          @RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.ASC, "typeCode", "sortNo").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<DataDictionary> records = dataDictionaryRepository.findByTypeCodeContainingIgnoreCase(typeCode, pageable);
        return ApiResponse.ok(PageResponse.from(records));
    }

    @GetMapping("/by-type/{typeCode}")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<DataDictionary>> byType(@PathVariable String typeCode) {
        return ApiResponse.ok(dataDictionaryRepository.findByTypeCodeOrderBySortNoAscIdDesc(typeCode));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<DataDictionary> create(@RequestBody DataDictionary request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        DataDictionary saved = dataDictionaryRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "数据字典", "新增字典项", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getItemName(), "list", null, "typeCode=" + saved.getTypeCode()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<DataDictionary> update(@PathVariable Long id, @RequestBody DataDictionary request, HttpServletRequest httpServletRequest) {
        DataDictionary entity = dataDictionaryRepository.findById(id).orElseThrow(() -> new BizException("字典项不存在"));
        entity.setTypeCode(request.getTypeCode());
        entity.setItemCode(request.getItemCode());
        entity.setItemName(request.getItemName());
        entity.setItemValue(request.getItemValue());
        entity.setSortNo(request.getSortNo());
        entity.setStatus(request.getStatus());
        entity.setRemark(request.getRemark());
        DataDictionary saved = dataDictionaryRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "数据字典", "更新字典项", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getItemName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        DataDictionary entity = dataDictionaryRepository.findById(id).orElseThrow(() -> new BizException("字典项不存在"));
        dataDictionaryRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "数据字典", "删除字典项", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getItemName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }
}
