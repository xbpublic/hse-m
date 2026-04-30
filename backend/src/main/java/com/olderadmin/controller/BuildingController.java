package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.facility.BuildingQuery;
import com.olderadmin.dto.facility.BuildingRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.Building;
import com.olderadmin.repository.BuildingRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.ApiIdempotencyService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import java.util.Comparator;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/buildings")
@RequiredArgsConstructor
public class BuildingController {

    private final BuildingRepository buildingRepository;
    private final VenueRepository venueRepository;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Building>> list(@Valid @ModelAttribute BuildingQuery query) {
        String keyword = safeText(query.getKeyword());
        List<Building> filtered = buildingRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getBuildingCode(), keyword)
                        || contains(item.getBuildingName(), keyword)
                        || contains(item.getAddress(), keyword))
                .filter(item -> query.getStatus() == null || query.getStatus().equals(item.getStatus()))
                .sorted(Comparator.comparing(Building::getId).reversed())
                .toList();
        return ApiResponse.ok(paginate(filtered, query.currentPage(), query.currentPageSize()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Building> create(@Valid @RequestBody BuildingRequest request, HttpServletRequest httpServletRequest) {
        Building saved = apiIdempotencyService.executeCreate(
                httpServletRequest,
                "POST:/api/admin/buildings",
                request,
                "BUILDING",
                buildingRepository::findById,
                () -> {
                    Building entity = new Building();
                    apply(entity, request, null);
                    return buildingRepository.save(entity);
                });
        log("楼栋管理", "新增楼栋", saved.getBuildingName(), "code=" + saved.getBuildingCode(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Building> update(@PathVariable Long id,
                                        @Valid @RequestBody BuildingRequest request,
                                        HttpServletRequest httpServletRequest) {
        Building entity = buildingRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_BUILDING_NOT_FOUND, "楼栋不存在"));
        apply(entity, request, id);
        Building saved = buildingRepository.save(entity);
        venueRepository.findByBuildingId(id).forEach(item -> {
            item.setBuildingCode(saved.getBuildingCode());
            item.setBuildingName(saved.getBuildingName());
            venueRepository.save(item);
        });
        log("楼栋管理", "更新楼栋", saved.getBuildingName(), "id=" + saved.getId(), httpServletRequest);
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Building entity = buildingRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_BUILDING_NOT_FOUND, "楼栋不存在"));
        if (venueRepository.countByBuildingId(id) > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_BUILDING_HAS_VENUES, "楼栋下仍存在房间，不可删除");
        }
        buildingRepository.deleteById(id);
        log("楼栋管理", "删除楼栋", entity.getBuildingName(), "id=" + id, httpServletRequest);
        return ApiResponse.ok("删除成功", null);
    }

    private void apply(Building entity, BuildingRequest request, Long currentId) {
        validateStatus(request.getStatus(), "楼栋状态不合法");
        entity.setBuildingCode(normalizeCode(request.getBuildingCode()));
        entity.setBuildingName(request.getBuildingName().trim());
        entity.setCampusCode(trimToNull(request.getCampusCode()));
        entity.setAddress(trimToNull(request.getAddress()));
        entity.setFloorCount(request.getFloorCount());
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setDescription(trimToNull(request.getDescription()));
        buildingRepository.findByBuildingCode(entity.getBuildingCode())
                .filter(item -> currentId == null || !item.getId().equals(currentId))
                .ifPresent(item -> {
                    throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_BUILDING_CODE_DUPLICATED, "楼栋编码已存在");
                });
    }

    private void validateStatus(Integer status, String message) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCodes.INVALID_PARAM, message);
        }
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase();
    }

    private void log(String module, String action, String target, String extra, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), module, action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "list", null, extra));
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<Building> paginate(List<Building> source, int page, int pageSize) {
        int fromIndex = Math.max((page - 1) * pageSize, 0);
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        List<Building> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Building>builder()
                .records(records)
                .total(source.size())
                .page(page)
                .size(pageSize)
                .pageSize(pageSize)
                .build();
    }
}
