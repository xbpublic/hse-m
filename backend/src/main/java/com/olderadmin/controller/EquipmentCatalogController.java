package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.facility.EquipmentCatalogQuery;
import com.olderadmin.dto.facility.EquipmentCatalogRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.EquipmentCatalog;
import com.olderadmin.repository.EquipmentCatalogRepository;
import com.olderadmin.repository.VenueEquipmentRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ApiIdempotencyService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/equipment-catalog")
@RequiredArgsConstructor
public class EquipmentCatalogController {

    private final EquipmentCatalogRepository equipmentCatalogRepository;
    private final VenueEquipmentRepository venueEquipmentRepository;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<EquipmentCatalog>> list(@Valid @ModelAttribute EquipmentCatalogQuery query) {
        String keyword = safeText(query.getKeyword());
        String equipmentCategory = safeText(query.getEquipmentCategory());
        List<EquipmentCatalog> filtered = equipmentCatalogRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getEquipmentCode(), keyword)
                        || contains(item.getEquipmentName(), keyword)
                        || contains(item.getDescription(), keyword))
                .filter(item -> equipmentCategory.isBlank()
                        || equipmentCategory.equalsIgnoreCase(item.getEquipmentCategory()))
                .filter(item -> query.getStatus() == null || query.getStatus().equals(item.getStatus()))
                .sorted(Comparator.comparing(EquipmentCatalog::getId).reversed())
                .toList();
        return ApiResponse.ok(paginate(filtered, query.currentPage(), query.currentPageSize()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EquipmentCatalog> create(@Valid @RequestBody EquipmentCatalogRequest request,
                                                HttpServletRequest httpServletRequest) {
        EquipmentCatalog saved = apiIdempotencyService.executeCreate(
                httpServletRequest,
                "POST:/api/admin/equipment-catalog",
                request,
                "EQUIPMENT_CATALOG",
                equipmentCatalogRepository::findById,
                () -> {
                    EquipmentCatalog entity = new EquipmentCatalog();
                    apply(entity, request, null);
                    return equipmentCatalogRepository.save(entity);
                });
        log("设备目录", "新增设备", saved.getEquipmentName(), "code=" + saved.getEquipmentCode(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EquipmentCatalog> update(@PathVariable Long id,
                                                @Valid @RequestBody EquipmentCatalogRequest request,
                                                HttpServletRequest httpServletRequest) {
        EquipmentCatalog entity = equipmentCatalogRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_EQUIPMENT_NOT_FOUND, "设备不存在"));
        apply(entity, request, id);
        EquipmentCatalog saved = equipmentCatalogRepository.save(entity);
        log("设备目录", "更新设备", saved.getEquipmentName(), "id=" + saved.getId(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        EquipmentCatalog entity = equipmentCatalogRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_EQUIPMENT_NOT_FOUND, "设备不存在"));
        if (venueEquipmentRepository.existsByEquipmentId(id)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_EQUIPMENT_REFERENCED, "该设备已被房间引用，不可删除");
        }
        equipmentCatalogRepository.deleteById(id);
        log("设备目录", "删除设备", entity.getEquipmentName(), "id=" + id, httpServletRequest);
        return ApiResponse.ok("删除成功", null);
    }

    private void apply(EquipmentCatalog entity, EquipmentCatalogRequest request, Long currentId) {
        validateBinaryFlag(request.getReservableFlag(), "是否可预约标记不合法");
        validateBinaryFlag(request.getConflictFlag(), "是否占用资源标记不合法");
        validateBinaryFlag(request.getStatus(), "设备状态不合法");
        String equipmentCode = request.getEquipmentCode().trim().toUpperCase();
        equipmentCatalogRepository.findByEquipmentCode(equipmentCode)
                .filter(item -> currentId == null || !item.getId().equals(currentId))
                .ifPresent(item -> {
                    throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_EQUIPMENT_CODE_DUPLICATED, "设备编码已存在");
                });
        entity.setEquipmentCode(equipmentCode);
        entity.setEquipmentName(request.getEquipmentName().trim());
        entity.setEquipmentCategory(request.getEquipmentCategory().trim());
        entity.setUnitName(defaultUnitName(request.getUnitName()));
        entity.setReservableFlag(request.getReservableFlag() == null ? 1 : request.getReservableFlag());
        entity.setConflictFlag(request.getConflictFlag() == null ? 1 : request.getConflictFlag());
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setDescription(trimToNull(request.getDescription()));
    }

    private void validateBinaryFlag(Integer value, String message) {
        if (value != null && value != 0 && value != 1) {
            throw new BizException(ErrorCodes.INVALID_PARAM, message);
        }
    }

    private String defaultUnitName(String unitName) {
        String normalized = trimToNull(unitName);
        return normalized == null ? "台" : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void log(String module, String action, String target, String extra, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), module, action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "list", null, extra));
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<EquipmentCatalog> paginate(List<EquipmentCatalog> source, int page, int pageSize) {
        int fromIndex = Math.max((page - 1) * pageSize, 0);
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        List<EquipmentCatalog> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<EquipmentCatalog>builder()
                .records(records)
                .total(source.size())
                .page(page)
                .size(pageSize)
                .pageSize(pageSize)
                .build();
    }
}
