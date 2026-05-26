package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.facility.SaveVenueEquipmentRequest;
import com.olderadmin.dto.facility.VenueEquipmentItemRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.EquipmentCatalog;
import com.olderadmin.model.Venue;
import com.olderadmin.model.VenueEquipment;
import com.olderadmin.repository.EquipmentCatalogRepository;
import com.olderadmin.repository.VenueEquipmentRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

@RestController
@RequestMapping("/api/admin/venues/{venueId}/equipment")
@RequiredArgsConstructor
public class VenueEquipmentController {

    private final VenueRepository venueRepository;
    private final VenueEquipmentRepository venueEquipmentRepository;
    private final EquipmentCatalogRepository equipmentCatalogRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<VenueEquipmentResponse>> list(@PathVariable Long venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        Map<Long, VenueEquipment> existingMap = new LinkedHashMap<>();
        for (VenueEquipment item : venueEquipmentRepository.findByVenueIdOrderByIdAsc(venueId)) {
            existingMap.put(item.getEquipmentId(), item);
        }
        List<VenueEquipmentResponse> rows = new ArrayList<>();
        for (EquipmentCatalog equipment : equipmentCatalogRepository.findAll().stream()
                .sorted(Comparator.comparing(EquipmentCatalog::getEquipmentCategory).thenComparing(EquipmentCatalog::getEquipmentName))
                .toList()) {
            VenueEquipment relation = existingMap.get(equipment.getId());
            VenueEquipmentResponse response = new VenueEquipmentResponse();
            response.setVenueId(venue.getId());
            response.setVenueName(venue.getName());
            response.setEquipmentId(equipment.getId());
            response.setEquipmentCode(equipment.getEquipmentCode());
            response.setEquipmentName(equipment.getEquipmentName());
            response.setEquipmentCategory(equipment.getEquipmentCategory());
            response.setUnitName(equipment.getUnitName());
            response.setQuantityTotal(relation == null ? 0 : relation.getQuantityTotal());
            response.setQuantityAvailable(relation == null ? 0 : relation.getQuantityAvailable());
            response.setReservableFlag(relation == null ? equipment.getReservableFlag() : relation.getReservableFlag());
            response.setConflictFlag(relation == null ? equipment.getConflictFlag() : relation.getConflictFlag());
            response.setStatus(relation == null ? 1 : relation.getStatus());
            response.setRemark(relation == null ? null : relation.getRemark());
            rows.add(response);
        }
        return ApiResponse.ok(rows);
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    @Transactional
    public ApiResponse<List<VenueEquipmentResponse>> save(@PathVariable Long venueId,
                                                          @Valid @RequestBody SaveVenueEquipmentRequest request,
                                                          HttpServletRequest httpServletRequest) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        List<VenueEquipmentItemRequest> items = request.getItems() == null ? List.of() : request.getItems();
        Map<Long, EquipmentCatalog> equipmentMap = new HashMap<>();
        for (EquipmentCatalog equipment : equipmentCatalogRepository.findAll()) {
            equipmentMap.put(equipment.getId(), equipment);
        }

        Set<Long> seen = new HashSet<>();
        List<VenueEquipment> entities = new ArrayList<>();
        for (VenueEquipmentItemRequest item : items) {
            if (!seen.add(item.getEquipmentId())) {
                throw new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_VENUE_EQUIPMENT_DUPLICATED, "设备配置存在重复项");
            }
            EquipmentCatalog equipment = equipmentMap.get(item.getEquipmentId());
            if (equipment == null) {
                throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_EQUIPMENT_NOT_FOUND, "设备不存在");
            }
            validateBinaryFlag(item.getReservableFlag(), "设备可预约标记不合法");
            validateBinaryFlag(item.getConflictFlag(), "设备冲突标记不合法");
            validateBinaryFlag(item.getStatus(), "设备配置状态不合法");

            int total = item.getQuantityTotal() == null ? 0 : item.getQuantityTotal();
            int available = item.getQuantityAvailable() == null ? total : item.getQuantityAvailable();
            if (available > total) {
                throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.FACILITY_VENUE_EQUIPMENT_INVALID_QUANTITY, "可用数量不能大于总数量");
            }
            if (total == 0) {
                continue;
            }
            VenueEquipment entity = new VenueEquipment();
            entity.setVenueId(venueId);
            entity.setEquipmentId(item.getEquipmentId());
            entity.setQuantityTotal(total);
            entity.setQuantityAvailable(available);
            entity.setReservableFlag(item.getReservableFlag() == null ? equipment.getReservableFlag() : item.getReservableFlag());
            entity.setConflictFlag(item.getConflictFlag() == null ? equipment.getConflictFlag() : item.getConflictFlag());
            entity.setStatus(item.getStatus() == null ? 1 : item.getStatus());
            entity.setRemark(trimToNull(item.getRemark()));
            entities.add(entity);
        }

        venueEquipmentRepository.deleteByVenueId(venueId);
        venueEquipmentRepository.flush();
        venueEquipmentRepository.saveAll(entities);
        venue.setEquipmentSummary(buildEquipmentSummary(entities, equipmentMap));
        venueRepository.save(venue);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地设备", "保存场地设备", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(venue.getName(), "detail", null, "equipmentCount=" + entities.size()));
        return list(venueId);
    }

    private String buildEquipmentSummary(List<VenueEquipment> entities, Map<Long, EquipmentCatalog> equipmentMap) {
        if (entities.isEmpty()) {
            return "";
        }
        return entities.stream()
                .sorted(Comparator.comparing(VenueEquipment::getEquipmentId))
                .map(item -> {
                    EquipmentCatalog equipment = equipmentMap.get(item.getEquipmentId());
                    String name = equipment == null ? String.valueOf(item.getEquipmentId()) : equipment.getEquipmentName();
                    String unit = equipment == null ? "" : equipment.getUnitName();
                    return name + item.getQuantityTotal() + unit;
                })
                .reduce((left, right) -> left + "、" + right)
                .orElse("");
    }

    private void validateBinaryFlag(Integer value, String message) {
        if (value != null && value != 0 && value != 1) {
            throw new BizException(ErrorCodes.INVALID_PARAM, message);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Data
    public static class VenueEquipmentResponse {
        private Long venueId;
        private String venueName;
        private Long equipmentId;
        private String equipmentCode;
        private String equipmentName;
        private String equipmentCategory;
        private String unitName;
        private Integer quantityTotal;
        private Integer quantityAvailable;
        private Integer reservableFlag;
        private Integer conflictFlag;
        private Integer status;
        private String remark;
    }
}
