package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.facility.VenueQuery;
import com.olderadmin.dto.facility.VenueRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.Building;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.ActivityPlanRepository;
import com.olderadmin.repository.BuildingRepository;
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

import java.util.Comparator;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueRepository venueRepository;
    private final BuildingRepository buildingRepository;
    private final VenueEquipmentRepository venueEquipmentRepository;
    private final ActivityPlanRepository activityPlanRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final ActivityBookingRepository activityBookingRepository;
    private final ApiIdempotencyService apiIdempotencyService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Venue>> list(@Valid @ModelAttribute VenueQuery query) {
        String keyword = safeText(query.getKeyword());
        List<Venue> filtered = venueRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getName(), keyword)
                        || contains(item.getType(), keyword)
                        || contains(item.getLocation(), keyword)
                        || contains(item.getBuildingName(), keyword)
                        || contains(item.getRoomNo(), keyword)
                        || contains(item.getDoorplateNo(), keyword)
                        || contains(item.getEquipmentSummary(), keyword))
                .filter(item -> query.getBuildingId() == null || query.getBuildingId().equals(item.getBuildingId()))
                .filter(item -> query.getStatus() == null || query.getStatus().equals(item.getStatus()))
                .sorted(Comparator
                        .comparing(Venue::getBuildingName, Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(Venue::getFloorNo, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(Venue::getRoomNo, Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(Venue::getId, Comparator.reverseOrder()))
                .toList();
        return ApiResponse.ok(paginate(filtered, query.currentPage(), query.currentPageSize()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Venue> create(@Valid @RequestBody VenueRequest request, HttpServletRequest httpServletRequest) {
        Venue saved = apiIdempotencyService.executeCreate(
                httpServletRequest,
                "POST:/api/venues",
                request,
                "VENUE",
                venueRepository::findById,
                () -> {
                    Venue entity = new Venue();
                    apply(entity, request, null);
                    return venueRepository.save(entity);
                });
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "新增房间场地", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null,
                        "roomCode=" + saved.getRoomCode() + ";building=" + safeText(saved.getBuildingName())));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Venue> update(@PathVariable Long id,
                                     @Valid @RequestBody VenueRequest request,
                                     HttpServletRequest httpServletRequest) {
        Venue entity = venueRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        apply(entity, request, id);
        Venue saved = venueRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "更新房间场地", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null,
                        "id=" + saved.getId() + ";roomCode=" + saved.getRoomCode()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        if (activityPlanRepository.existsByVenueId(id)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_VENUE_IN_USE, "房间已被活动计划引用，不可删除");
        }
        List<ActivityOccurrence> occurrences = activityOccurrenceRepository.findByVenueId(id);
        List<Long> occurrenceIds = occurrences.stream().map(ActivityOccurrence::getId).toList();
        if (!occurrenceIds.isEmpty() && activityBookingRepository.existsByOccurrenceIdIn(occurrenceIds)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_VENUE_IN_USE, "房间已被预约记录引用，不可删除");
        }
        if (!occurrences.isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_VENUE_IN_USE, "房间已被活动场次引用，不可删除");
        }
        venueEquipmentRepository.deleteByVenueId(id);
        venueRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "删除房间场地", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(venue.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private void apply(Venue entity, VenueRequest request, Long currentId) {
        validateBinaryFlag(request.getStatus(), "场地状态不合法");
        validateBinaryFlag(request.getSupportsRecurring(), "是否支持周期编排标记不合法");
        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_BUILDING_NOT_FOUND, "楼栋不存在"));
        if (building.getStatus() == null || building.getStatus() != 1) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.FACILITY_BUILDING_DISABLED, "所属楼栋已停用");
        }
        if (request.getMinBookingMinutes() != null && request.getMaxBookingMinutes() != null
                && request.getMinBookingMinutes() > request.getMaxBookingMinutes()) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "最短预约时长不能大于最长预约时长");
        }
        String roomCode = trimToNull(request.getRoomCode());
        if (roomCode == null) {
            roomCode = buildRoomCode(building.getBuildingCode(), request.getFloorNo(), request.getRoomNo());
        } else {
            roomCode = roomCode.trim().toUpperCase();
        }
        venueRepository.findByRoomCode(roomCode)
                .filter(item -> currentId == null || !item.getId().equals(currentId))
                .ifPresent(item -> {
                    throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_ROOM_CODE_DUPLICATED, "房间编码已存在");
                });

        entity.setBuildingId(building.getId());
        entity.setBuildingCode(building.getBuildingCode());
        entity.setBuildingName(building.getBuildingName());
        entity.setFloorNo(request.getFloorNo());
        entity.setFloorLabel(defaultFloorLabel(request.getFloorLabel(), request.getFloorNo()));
        entity.setRoomNo(request.getRoomNo().trim());
        entity.setRoomCode(roomCode);
        entity.setDoorplateNo(trimToNull(request.getDoorplateNo()));
        entity.setName(request.getName().trim());
        entity.setType(request.getType().trim());
        entity.setCapacity(request.getCapacity());
        entity.setLocation(trimToNull(request.getLocation()));
        entity.setAreaSquareMeters(request.getAreaSquareMeters());
        entity.setOpenTime(trimToNull(request.getOpenTime()));
        entity.setCloseTime(trimToNull(request.getCloseTime()));
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setDescription(trimToNull(request.getDescription()));
        entity.setSupportsRecurring(request.getSupportsRecurring() == null ? 1 : request.getSupportsRecurring());
        entity.setMinBookingMinutes(request.getMinBookingMinutes());
        entity.setMaxBookingMinutes(request.getMaxBookingMinutes());
        entity.setManagerUserId(request.getManagerUserId());
    }

    private void validateBinaryFlag(Integer value, String message) {
        if (value != null && value != 0 && value != 1) {
            throw new BizException(ErrorCodes.INVALID_PARAM, message);
        }
    }

    private String defaultFloorLabel(String floorLabel, Integer floorNo) {
        String normalized = trimToNull(floorLabel);
        return normalized == null ? floorNo + "层" : normalized;
    }

    private String buildRoomCode(String buildingCode, Integer floorNo, String roomNo) {
        String left = trimToNull(buildingCode) == null ? "BLD" : buildingCode.trim().toUpperCase();
        String room = roomNo.trim().toUpperCase();
        return left + "-" + floorNo + "-" + room;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String safeText(String text) {
        return text == null ? "" : text.trim();
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<Venue> paginate(List<Venue> source, int page, int pageSize) {
        int fromIndex = Math.max((page - 1) * pageSize, 0);
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        List<Venue> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Venue>builder()
                .records(records)
                .total(source.size())
                .page(page)
                .size(pageSize)
                .pageSize(pageSize)
                .build();
    }
}
