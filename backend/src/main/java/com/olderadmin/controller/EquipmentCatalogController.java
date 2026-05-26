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
import com.olderadmin.model.Venue;
import com.olderadmin.model.VenueEquipment;
import com.olderadmin.repository.EquipmentCatalogRepository;
import com.olderadmin.repository.VenueEquipmentRepository;
import com.olderadmin.repository.VenueRepository;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/admin/equipment-catalog")
@RequiredArgsConstructor
public class EquipmentCatalogController {

    private final EquipmentCatalogRepository equipmentCatalogRepository;
    private final VenueEquipmentRepository venueEquipmentRepository;
    private final VenueRepository venueRepository;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<EquipmentCatalogResponse>> list(@Valid @ModelAttribute EquipmentCatalogQuery query) {
        Map<Long, List<String>> venueNameMap = buildVenueNameMap();
        List<EquipmentCatalog> filtered = equipmentCatalogRepository.findAll().stream()
                .filter(item -> matchesBaseFilters(item, query))
                .filter(item -> matchesActionFilters(item, query))
                .sorted(Comparator.comparing(EquipmentCatalog::getId).reversed())
                .toList();
        List<EquipmentCatalogResponse> rows = filtered.stream()
                .map(item -> EquipmentCatalogResponse.from(item, venueNameMap.getOrDefault(item.getId(), List.of())))
                .toList();
        return ApiResponse.ok(paginate(rows, query.currentPage(), query.currentPageSize()));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<EquipmentCatalogSummaryResponse> summary(@Valid @ModelAttribute EquipmentCatalogQuery query) {
        List<EquipmentCatalog> baseFiltered = equipmentCatalogRepository.findAll().stream()
                .filter(item -> matchesBaseFilters(item, query))
                .toList();
        EquipmentCatalogSummaryResponse summary = new EquipmentCatalogSummaryResponse();
        summary.setTotal(baseFiltered.size());
        summary.setEnabledCount(countByFlag(baseFiltered, EquipmentCatalog::getStatus, 1));
        summary.setDisabledCount(countByFlag(baseFiltered, EquipmentCatalog::getStatus, 0));
        summary.setReservableCount(countByFlag(baseFiltered, EquipmentCatalog::getReservableFlag, 1));
        summary.setConflictCount(countByFlag(baseFiltered, EquipmentCatalog::getConflictFlag, 1));
        summary.setCategoryCount((int) baseFiltered.stream()
                .map(EquipmentCatalog::getEquipmentCategory)
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .count());
        return ApiResponse.ok(summary);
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

    private Map<Long, List<String>> buildVenueNameMap() {
        Map<Long, String> venueNames = new HashMap<>();
        for (Venue venue : venueRepository.findAll()) {
            venueNames.put(venue.getId(), venue.getName());
        }
        Map<Long, List<String>> result = new HashMap<>();
        for (VenueEquipment relation : venueEquipmentRepository.findAll()) {
            if (relation.getQuantityTotal() == null || relation.getQuantityTotal() <= 0) {
                continue;
            }
            String venueName = venueNames.get(relation.getVenueId());
            if (venueName == null || venueName.isBlank()) {
                continue;
            }
            result.computeIfAbsent(relation.getEquipmentId(), key -> new ArrayList<>()).add(venueName);
        }
        result.values().forEach(names -> names.sort(String::compareTo));
        return result;
    }

    private boolean matchesBaseFilters(EquipmentCatalog item, EquipmentCatalogQuery query) {
        String keyword = safeText(query.getKeyword());
        String equipmentCategory = safeText(query.getEquipmentCategory());
        LocalDateTime createdStart = query.getCreatedStart() == null ? null : query.getCreatedStart().atStartOfDay();
        LocalDateTime createdEnd = query.getCreatedEnd() == null ? null : query.getCreatedEnd().plusDays(1).atStartOfDay();
        return (keyword.isBlank()
                || contains(item.getEquipmentCode(), keyword)
                || contains(item.getEquipmentName(), keyword)
                || contains(item.getDescription(), keyword))
                && (equipmentCategory.isBlank() || equipmentCategory.equalsIgnoreCase(item.getEquipmentCategory()))
                && (createdStart == null || !item.getCreatedAt().isBefore(createdStart))
                && (createdEnd == null || item.getCreatedAt().isBefore(createdEnd));
    }

    private boolean matchesActionFilters(EquipmentCatalog item, EquipmentCatalogQuery query) {
        return (query.getStatus() == null || query.getStatus().equals(item.getStatus()))
                && (query.getReservableFlag() == null || query.getReservableFlag().equals(item.getReservableFlag()))
                && (query.getConflictFlag() == null || query.getConflictFlag().equals(item.getConflictFlag()));
    }

    private int countByFlag(List<EquipmentCatalog> source, java.util.function.Function<EquipmentCatalog, Integer> getter, int expected) {
        return (int) source.stream()
                .filter(item -> getter.apply(item) != null && getter.apply(item) == expected)
                .count();
    }

    private <T> PageResponse<T> paginate(List<T> source, int page, int pageSize) {
        int fromIndex = Math.max((page - 1) * pageSize, 0);
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        List<T> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<T>builder()
                .records(records)
                .total(source.size())
                .page(page)
                .size(pageSize)
                .pageSize(pageSize)
                .build();
    }

    @lombok.Data
    public static class EquipmentCatalogResponse {
        private Long id;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private String equipmentCode;
        private String equipmentName;
        private String equipmentCategory;
        private String unitName;
        private Integer reservableFlag;
        private Integer conflictFlag;
        private Integer status;
        private String description;
        private List<String> venueNames = List.of();
        private Integer venueCount = 0;

        public static EquipmentCatalogResponse from(EquipmentCatalog entity, List<String> venueNames) {
            EquipmentCatalogResponse response = new EquipmentCatalogResponse();
            response.setId(entity.getId());
            response.setCreatedAt(entity.getCreatedAt());
            response.setUpdatedAt(entity.getUpdatedAt());
            response.setEquipmentCode(entity.getEquipmentCode());
            response.setEquipmentName(entity.getEquipmentName());
            response.setEquipmentCategory(entity.getEquipmentCategory());
            response.setUnitName(entity.getUnitName());
            response.setReservableFlag(entity.getReservableFlag());
            response.setConflictFlag(entity.getConflictFlag());
            response.setStatus(entity.getStatus());
            response.setDescription(entity.getDescription());
            response.setVenueNames(venueNames == null ? List.of() : venueNames);
            response.setVenueCount(response.getVenueNames().size());
            return response;
        }
    }

    @lombok.Data
    public static class EquipmentCatalogSummaryResponse {
        private int total;
        private int enabledCount;
        private int disabledCount;
        private int reservableCount;
        private int conflictCount;
        private int categoryCount;
    }
}
