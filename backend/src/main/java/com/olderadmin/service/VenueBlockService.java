package com.olderadmin.service;

import com.olderadmin.common.PageResponse;
import com.olderadmin.dto.facility.VenueBlockCancelRequest;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.facility.VenueBlockRequest;
import com.olderadmin.dto.facility.VenueBlockQuery;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.Venue;
import com.olderadmin.model.VenueBlock;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.VenueBlockRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.security.SecurityUtils;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class VenueBlockService {

    private static final List<String> EFFECTIVE_OCCURRENCE_STATUSES = List.of("PUBLISHED", "FULL");

    private final VenueRepository venueRepository;
    private final VenueBlockRepository venueBlockRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final StringRedisTemplate stringRedisTemplate;

    public PageResponse<VenueBlockResponse> list(VenueBlockQuery query) {
        String keyword = safeText(query.getKeyword());
        String blockType = safeText(query.getBlockType());
        List<VenueBlockResponse> records = venueBlockRepository.findAll().stream()
                .filter(item -> query.getVenueId() == null || Objects.equals(query.getVenueId(), item.getVenueId()))
                .filter(item -> query.getStatus() == null || Objects.equals(query.getStatus(), item.getStatus()))
                .filter(item -> blockType.isBlank() || blockType.equalsIgnoreCase(item.getBlockType()))
                .filter(item -> query.getStartDate() == null || !item.getEndTime().toLocalDate().isBefore(query.getStartDate()))
                .filter(item -> query.getEndDate() == null || !item.getStartTime().toLocalDate().isAfter(query.getEndDate()))
                .filter(item -> keyword.isBlank()
                        || contains(item.getBlockName(), keyword)
                        || contains(item.getReason(), keyword)
                        || contains(item.getVenueName(), keyword)
                        || contains(item.getBuildingName(), keyword)
                        || contains(item.getRoomNo(), keyword))
                .sorted(Comparator.comparing(VenueBlock::getStatus, Comparator.nullsLast(Integer::compareTo)).reversed()
                        .thenComparing(VenueBlock::getStartTime, Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparing(VenueBlock::getId, Comparator.reverseOrder()))
                .map(this::toResponse)
                .toList();
        return paginate(records, query.currentPage(), query.currentPageSize());
    }

    @Transactional
    public VenueBlockResponse create(VenueBlockRequest request) {
        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        validateTimeRange(request.getStartTime(), request.getEndTime());

        String clientRequestId = trimToNull(request.getClientRequestId());
        if (clientRequestId != null) {
            VenueBlock existing = venueBlockRepository.findByVenueIdAndClientRequestId(venue.getId(), clientRequestId).orElse(null);
            if (existing != null) {
                return toResponse(existing);
            }
        }

        String normalizedBlockType = request.getBlockType().trim().toUpperCase();
        String normalizedBlockName = request.getBlockName().trim();
        VenueBlock duplicated = venueBlockRepository
                .findByVenueIdAndBlockTypeAndBlockNameAndStartTimeAndEndTimeAndStatus(
                        venue.getId(),
                        normalizedBlockType,
                        normalizedBlockName,
                        request.getStartTime(),
                        request.getEndTime(),
                        1)
                .orElse(null);
        if (duplicated != null) {
            throw conflict("存在完全相同的封场记录", List.of(buildExistingBlockConflict("DUPLICATED", duplicated)));
        }

        List<BlockConflictItem> conflicts = collectConflicts(venue, request.getStartTime(), request.getEndTime(), null);
        if (!conflicts.isEmpty()) {
            throw conflict("封场时间与现有安排冲突，请调整后再提交", conflicts);
        }

        VenueBlock entity = new VenueBlock();
        entity.setVenueId(venue.getId());
        entity.setVenueName(venue.getName());
        entity.setBuildingName(venue.getBuildingName());
        entity.setRoomNo(venue.getRoomNo());
        entity.setBlockType(normalizedBlockType);
        entity.setBlockName(normalizedBlockName);
        entity.setStartTime(request.getStartTime());
        entity.setEndTime(request.getEndTime());
        entity.setStatus(1);
        entity.setReason(trimToNull(request.getReason()));
        entity.setClientRequestId(clientRequestId);

        VenueBlock saved = venueBlockRepository.save(entity);
        invalidateWeekCache(saved.getVenueId(), saved.getStartTime(), saved.getEndTime());
        return toResponse(saved);
    }

    @Transactional
    public VenueBlockResponse update(Long id, VenueBlockRequest request) {
        VenueBlock entity = venueBlockRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_BLOCK_NOT_FOUND, "封场记录不存在"));
        if (entity.getStatus() != null && entity.getStatus() == 0) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "已取消的封场记录不能编辑");
        }

        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_NOT_FOUND, "场地不存在"));
        validateTimeRange(request.getStartTime(), request.getEndTime());

        String normalizedBlockType = request.getBlockType().trim().toUpperCase();
        String normalizedBlockName = request.getBlockName().trim();
        VenueBlock duplicated = venueBlockRepository
                .findByVenueIdAndBlockTypeAndBlockNameAndStartTimeAndEndTimeAndStatus(
                        venue.getId(),
                        normalizedBlockType,
                        normalizedBlockName,
                        request.getStartTime(),
                        request.getEndTime(),
                        1)
                .orElse(null);
        if (duplicated != null && !Objects.equals(duplicated.getId(), id)) {
            throw conflict("存在完全相同的封场记录", List.of(buildExistingBlockConflict("DUPLICATED", duplicated)));
        }

        List<BlockConflictItem> conflicts = collectConflicts(venue, request.getStartTime(), request.getEndTime(), id);
        if (!conflicts.isEmpty()) {
            throw conflict("封场时间与现有安排冲突，请调整后再提交", conflicts);
        }

        LocalDateTime oldStart = entity.getStartTime();
        LocalDateTime oldEnd = entity.getEndTime();
        Long oldVenueId = entity.getVenueId();

        entity.setVenueId(venue.getId());
        entity.setVenueName(venue.getName());
        entity.setBuildingName(venue.getBuildingName());
        entity.setRoomNo(venue.getRoomNo());
        entity.setBlockType(normalizedBlockType);
        entity.setBlockName(normalizedBlockName);
        entity.setStartTime(request.getStartTime());
        entity.setEndTime(request.getEndTime());
        entity.setReason(trimToNull(request.getReason()));

        VenueBlock saved = venueBlockRepository.save(entity);
        invalidateWeekCache(oldVenueId, oldStart, oldEnd);
        invalidateWeekCache(saved.getVenueId(), saved.getStartTime(), saved.getEndTime());
        return toResponse(saved);
    }

    @Transactional
    public VenueBlockResponse cancel(Long id, VenueBlockCancelRequest request) {
        VenueBlock entity = venueBlockRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, ErrorCodes.FACILITY_VENUE_BLOCK_NOT_FOUND, "封场记录不存在"));
        if (entity.getStatus() != null && entity.getStatus() == 0) {
            return toResponse(entity);
        }
        entity.setStatus(0);
        entity.setCancelReason(trimToNull(request == null ? null : request.getReason()));
        entity.setCancelledBy(SecurityUtils.currentUser().getRealName());
        entity.setCancelledAt(LocalDateTime.now());
        VenueBlock saved = venueBlockRepository.save(entity);
        invalidateWeekCache(saved.getVenueId(), saved.getStartTime(), saved.getEndTime());
        return toResponse(saved);
    }

    private void validateTimeRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null || endTime == null) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "封场开始时间和结束时间不能为空");
        }
        if (!endTime.isAfter(startTime)) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "封场结束时间必须晚于开始时间");
        }
    }

    private List<BlockConflictItem> collectConflicts(Venue venue, LocalDateTime startTime, LocalDateTime endTime, Long ignoredBlockId) {
        List<BlockConflictItem> conflicts = new ArrayList<>();
        for (VenueBlock item : venueBlockRepository.findByVenueIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThan(
                venue.getId(), 1, endTime, startTime)) {
            if (Objects.equals(item.getId(), ignoredBlockId)) {
                continue;
            }
            conflicts.add(buildExistingBlockConflict("BLOCK", item));
        }
        for (ActivityOccurrence item : activityOccurrenceRepository.findByVenueIdAndOccurrenceStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                venue.getId(), EFFECTIVE_OCCURRENCE_STATUSES, endTime, startTime)) {
            conflicts.add(buildOccurrenceConflict(item));
        }
        return conflicts;
    }

    private BizException conflict(String message, List<BlockConflictItem> conflicts) {
        BlockConflictPayload payload = new BlockConflictPayload();
        payload.setConflictCount(conflicts.size());
        payload.setConflicts(conflicts);
        return new BizException(HttpStatus.CONFLICT, ErrorCodes.FACILITY_VENUE_TIME_BLOCK_CONFLICT, message, payload);
    }

    private BlockConflictItem buildExistingBlockConflict(String conflictType, VenueBlock block) {
        BlockConflictItem item = new BlockConflictItem();
        item.setConflictType(conflictType);
        item.setBlockId(block.getId());
        item.setBlockType(block.getBlockType());
        item.setBlockName(block.getBlockName());
        item.setStartTime(block.getStartTime());
        item.setEndTime(block.getEndTime());
        item.setReason(block.getReason());
        item.setSuggestion("请调整封场时间，或先处理已有封场记录后再提交");
        return item;
    }

    private BlockConflictItem buildOccurrenceConflict(ActivityOccurrence occurrence) {
        BlockConflictItem item = new BlockConflictItem();
        item.setConflictType("OCCURRENCE");
        item.setOccurrenceId(occurrence.getId());
        item.setOccurrenceTitle(occurrence.getTitle());
        item.setStartTime(occurrence.getStartTime());
        item.setEndTime(occurrence.getEndTime());
        item.setReason("有效活动场次占用");
        item.setSuggestion("请先改期、取消或更换该活动场地后再封场");
        return item;
    }

    private VenueBlockResponse toResponse(VenueBlock entity) {
        VenueBlockResponse response = new VenueBlockResponse();
        response.setId(entity.getId());
        response.setVenueId(entity.getVenueId());
        response.setVenueName(entity.getVenueName());
        response.setBuildingName(entity.getBuildingName());
        response.setRoomNo(entity.getRoomNo());
        response.setBlockType(entity.getBlockType());
        response.setBlockName(entity.getBlockName());
        response.setStartTime(entity.getStartTime());
        response.setEndTime(entity.getEndTime());
        response.setStatus(entity.getStatus());
        response.setReason(entity.getReason());
        response.setClientRequestId(entity.getClientRequestId());
        response.setCancelReason(entity.getCancelReason());
        response.setCancelledBy(entity.getCancelledBy());
        response.setCancelledAt(entity.getCancelledAt());
        response.setCreatedAt(entity.getCreatedAt());
        response.setUpdatedAt(entity.getUpdatedAt());
        return response;
    }

    private void invalidateWeekCache(Long venueId, LocalDateTime startTime, LocalDateTime endTime) {
        LocalDate startDate = startTime.toLocalDate();
        LocalDate endDate = endTime.minusSeconds(1).toLocalDate();
        Set<String> keys = new LinkedHashSet<>();
        LocalDate cursor = weekStartOf(startDate);
        LocalDate endWeek = weekStartOf(endDate);
        while (!cursor.isAfter(endWeek)) {
            keys.add("activity:timetable:week:admin:" + cursor + ":all:false");
            keys.add("activity:timetable:week:admin:" + cursor + ":all:true");
            keys.add("activity:timetable:week:admin:" + cursor + ":" + venueId + ":false");
            keys.add("activity:timetable:week:admin:" + cursor + ":" + venueId + ":true");
            cursor = cursor.plusWeeks(1);
        }
        try {
            stringRedisTemplate.delete(keys);
        } catch (RuntimeException ignored) {
        }
    }

    private LocalDate weekStartOf(LocalDate date) {
        return date.with(DayOfWeek.MONDAY);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean contains(String text, String keyword) {
        return text != null && keyword != null && text.toLowerCase().contains(keyword.toLowerCase());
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

    @Data
    public static class VenueBlockResponse {
        private Long id;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String blockType;
        private String blockName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer status;
        private String reason;
        private String clientRequestId;
        private String cancelReason;
        private String cancelledBy;
        private LocalDateTime cancelledAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    public static class BlockConflictPayload {
        private int conflictCount;
        private List<BlockConflictItem> conflicts = new ArrayList<>();
    }

    @Data
    public static class BlockConflictItem {
        private String conflictType;
        private Long blockId;
        private String blockType;
        private String blockName;
        private Long occurrenceId;
        private String occurrenceTitle;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String reason;
        private String suggestion;
    }
}
