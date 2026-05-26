package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.DataDictionary;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.DataDictionaryRepository;
import com.olderadmin.repository.VenueRepository;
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
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/dictionaries")
@RequiredArgsConstructor
public class DataDictionaryController {

    private final DataDictionaryRepository dataDictionaryRepository;
    private final VenueRepository venueRepository;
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
        validateDictionaryUnique(request, null);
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
        ensureDictionaryIdentifiersCanBeUpdated(entity, request);
        validateDictionaryUnique(request, id);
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
        ensureDictionaryCanBeDeleted(entity);
        dataDictionaryRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "数据字典", "删除字典项", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getItemName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private void ensureDictionaryCanBeDeleted(DataDictionary entity) {
        if (!"VENUE_TYPE".equals(entity.getTypeCode())) {
            return;
        }
        if (isVenueTypeInUse(entity)) {
            throw new BizException("该房间类型已有房间使用，不能删除；如不再新增使用，请改为停用");
        }
    }

    private void ensureDictionaryIdentifiersCanBeUpdated(DataDictionary entity, DataDictionary request) {
        if (!"VENUE_TYPE".equals(entity.getTypeCode()) || !isVenueTypeInUse(entity)) {
            return;
        }
        boolean identifierChanged = !sameText(entity.getTypeCode(), request.getTypeCode())
                || !sameText(entity.getItemCode(), request.getItemCode())
                || !sameText(entity.getItemName(), request.getItemName())
                || !sameText(entity.getItemValue(), request.getItemValue());
        if (identifierChanged) {
            throw new BizException("该房间类型已有房间使用，不能修改类型编码、名称或取值；可调整排序、状态或备注");
        }
    }

    private boolean isVenueTypeInUse(DataDictionary entity) {
        Set<String> referencedValues = dictionaryIdentifiers(entity);
        if (referencedValues.isEmpty()) {
            return false;
        }
        return venueRepository.findAll().stream()
                .map(Venue::getType)
                .filter(Objects::nonNull)
                .map(this::normalize)
                .anyMatch(referencedValues::contains);
    }

    private void validateDictionaryUnique(DataDictionary request, Long currentId) {
        String typeCode = normalize(request.getTypeCode());
        if (typeCode.isBlank()) {
            throw new BizException("字典类型不能为空");
        }
        Set<String> currentIdentifiers = dictionaryIdentifiers(request);
        if (currentIdentifiers.isEmpty()) {
            throw new BizException("字典编码、名称或取值不能为空");
        }
        for (DataDictionary item : dataDictionaryRepository.findAll()) {
            if (currentId != null && currentId.equals(item.getId())) {
                continue;
            }
            if (!typeCode.equals(normalize(item.getTypeCode()))) {
                continue;
            }
            Set<String> existingIdentifiers = dictionaryIdentifiers(item);
            boolean duplicated = currentIdentifiers.stream().anyMatch(existingIdentifiers::contains);
            if (duplicated) {
                throw new BizException("同一字典类型下，编码、名称或取值不能重复");
            }
        }
    }

    private Set<String> dictionaryIdentifiers(DataDictionary entity) {
        Set<String> values = new LinkedHashSet<>();
        addIfPresent(values, entity.getItemCode());
        addIfPresent(values, entity.getItemName());
        addIfPresent(values, entity.getItemValue());
        return values;
    }

    private boolean sameText(String left, String right) {
        return normalize(left).equals(normalize(right));
    }

    private void addIfPresent(Set<String> values, String value) {
        String normalized = normalize(value);
        if (!normalized.isBlank()) {
            values.add(normalized);
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
