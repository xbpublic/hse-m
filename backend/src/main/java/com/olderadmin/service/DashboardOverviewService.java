package com.olderadmin.service;

import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.Building;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.BuildingRepository;
import com.olderadmin.repository.VenueRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardOverviewService {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final Set<String> LIVE_STATUSES = Set.of("PUBLISHED", "FULL");
    private static final Set<String> ATTENTION_STATUSES = Set.of("LOCKED", "CANCELLED");
    private static final List<String> FILTER_ORDER = List.of("ALL", "RUNNING", "UPCOMING", "IDLE", "DISABLED", "ABNORMAL");

    private final BuildingRepository buildingRepository;
    private final VenueRepository venueRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;

    public OverviewResponse overview(Long requestedBuildingId, String requestedStatus) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();

        List<Building> buildings = buildingRepository.findAll().stream()
                .sorted(Comparator
                        .comparing((Building item) -> item.getStatus() == null || item.getStatus() == 1 ? 0 : 1)
                        .thenComparing(Building::getId))
                .toList();
        List<Venue> allVenues = venueRepository.findAll();
        Map<Long, List<Venue>> venuesByBuilding = allVenues.stream()
                .filter(item -> item.getBuildingId() != null)
                .collect(Collectors.groupingBy(Venue::getBuildingId));

        Building selectedBuilding = selectBuilding(buildings, requestedBuildingId, venuesByBuilding);
        String selectedStatus = normalizeStatus(requestedStatus);
        if (selectedBuilding == null) {
            return emptyResponse(now, selectedStatus, buildings, venuesByBuilding);
        }

        List<Venue> venues = new ArrayList<>(venuesByBuilding.getOrDefault(selectedBuilding.getId(), List.of()));
        venues.sort(Comparator
                .comparing(Venue::getFloorNo, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Venue::getRoomNo, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(Venue::getName, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(Venue::getId));

        Map<Long, Venue> venueById = venues.stream()
                .filter(item -> item.getId() != null)
                .collect(Collectors.toMap(Venue::getId, Function.identity(), (left, right) -> left));
        List<ActivityOccurrence> todayOccurrences = activityOccurrenceRepository
                .findByOccurrenceDateBetweenOrderByVenueIdAscStartTimeAsc(today, today).stream()
                .filter(item -> item.getVenueId() != null && venueById.containsKey(item.getVenueId()))
                .toList();
        Map<Long, List<ActivityOccurrence>> occurrencesByVenue = todayOccurrences.stream()
                .collect(Collectors.groupingBy(ActivityOccurrence::getVenueId));

        List<RoomCard> allRooms = venues.stream()
                .map(venue -> toRoomCard(venue, occurrencesByVenue.getOrDefault(venue.getId(), List.of()), now))
                .toList();
        List<RoomCard> visibleRooms = allRooms.stream()
                .filter(room -> "ALL".equals(selectedStatus) || selectedStatus.equals(room.getStatus()))
                .toList();

        Map<String, Long> statusCounts = allRooms.stream()
                .collect(Collectors.groupingBy(RoomCard::getStatus, Collectors.counting()));

        OverviewResponse response = new OverviewResponse();
        response.setUpdatedAt(now);
        response.setSelectedBuildingId(selectedBuilding.getId());
        response.setSelectedBuildingName(selectedBuilding.getBuildingName());
        response.setSelectedStatus(selectedStatus);
        response.setBuildings(buildingOptions(buildings, venuesByBuilding));
        response.setStatusFilters(statusFilters(allRooms.size(), statusCounts));
        response.setMetrics(metrics(allRooms));
        response.setFloors(floorBoards(visibleRooms));
        response.setFocusItems(focusItems(visibleRooms));
        return response;
    }

    private OverviewResponse emptyResponse(LocalDateTime now,
                                           String selectedStatus,
                                           List<Building> buildings,
                                           Map<Long, List<Venue>> venuesByBuilding) {
        OverviewResponse response = new OverviewResponse();
        response.setUpdatedAt(now);
        response.setSelectedStatus(selectedStatus);
        response.setBuildings(buildingOptions(buildings, venuesByBuilding));
        response.setStatusFilters(statusFilters(0, Map.of()));
        response.setMetrics(new OverviewMetrics());
        response.setFloors(List.of());
        response.setFocusItems(List.of());
        return response;
    }

    private Building selectBuilding(List<Building> buildings,
                                    Long requestedBuildingId,
                                    Map<Long, List<Venue>> venuesByBuilding) {
        if (buildings.isEmpty()) {
            return null;
        }
        if (requestedBuildingId != null) {
            return buildings.stream()
                    .filter(item -> requestedBuildingId.equals(item.getId()))
                    .findFirst()
                    .orElse(buildings.get(0));
        }
        return buildings.stream()
                .filter(item -> item.getStatus() == null || item.getStatus() == 1)
                .max(Comparator
                        .comparingInt((Building item) -> venuesByBuilding.getOrDefault(item.getId(), List.of()).size())
                        .thenComparing(Building::getId, Comparator.nullsLast(Long::compareTo)))
                .orElse(buildings.get(0));
    }

    private List<BuildingOption> buildingOptions(List<Building> buildings, Map<Long, List<Venue>> venuesByBuilding) {
        return buildings.stream().map(building -> {
            List<Venue> venues = venuesByBuilding.getOrDefault(building.getId(), List.of());
            BuildingOption option = new BuildingOption();
            option.setId(building.getId());
            option.setCode(building.getBuildingCode());
            option.setName(building.getBuildingName());
            option.setStatus(building.getStatus());
            option.setFloorCount(resolveFloorCount(building, venues));
            option.setVenueCount(venues.size());
            option.setActiveVenueCount(venues.stream().filter(this::isVenueEnabled).count());
            option.setSummary(option.getActiveVenueCount() + " / " + option.getVenueCount());
            return option;
        }).sorted(Comparator
                .comparing((BuildingOption item) -> item.getStatus() == null || item.getStatus() == 1 ? 0 : 1)
                .thenComparing(BuildingOption::getVenueCount, Comparator.reverseOrder())
                .thenComparing(BuildingOption::getId, Comparator.nullsLast(Long::compareTo)))
                .toList();
    }

    private int resolveFloorCount(Building building, List<Venue> venues) {
        if (building.getFloorCount() != null && building.getFloorCount() > 0) {
            return building.getFloorCount();
        }
        return venues.stream()
                .map(Venue::getFloorNo)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);
    }

    private List<StatusFilterItem> statusFilters(long totalCount, Map<String, Long> counts) {
        return FILTER_ORDER.stream().map(key -> {
            StatusFilterItem item = new StatusFilterItem();
            item.setKey(key);
            item.setLabel(statusLabel(key));
            item.setCount("ALL".equals(key) ? totalCount : counts.getOrDefault(key, 0L));
            return item;
        }).toList();
    }

    private OverviewMetrics metrics(List<RoomCard> rooms) {
        OverviewMetrics metrics = new OverviewMetrics();
        metrics.setOpenVenueCount(rooms.stream()
                .filter(item -> !"DISABLED".equals(item.getStatus()) && !"ABNORMAL".equals(item.getStatus()))
                .count());
        metrics.setRunningVenueCount(rooms.stream().filter(item -> "RUNNING".equals(item.getStatus())).count());
        metrics.setUpcomingVenueCount(rooms.stream().filter(item -> "UPCOMING".equals(item.getStatus())).count());
        metrics.setAbnormalVenueCount(rooms.stream()
                .filter(item -> "DISABLED".equals(item.getStatus()) || "ABNORMAL".equals(item.getStatus()))
                .count());
        metrics.setTotalPeople(rooms.stream()
                .filter(item -> "RUNNING".equals(item.getStatus()))
                .map(RoomCard::getOccupied)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum());
        return metrics;
    }

    private List<FloorBoard> floorBoards(List<RoomCard> rooms) {
        Map<String, List<RoomCard>> grouped = rooms.stream()
                .collect(Collectors.groupingBy(this::floorKey, LinkedHashMap::new, Collectors.toList()));
        return grouped.entrySet().stream()
                .map(entry -> {
                    List<RoomCard> floorRooms = entry.getValue();
                    RoomCard first = floorRooms.get(0);
                    long active = floorRooms.stream().filter(item -> "RUNNING".equals(item.getStatus())).count();
                    long usable = floorRooms.stream()
                            .filter(item -> !"DISABLED".equals(item.getStatus()) && !"ABNORMAL".equals(item.getStatus()))
                            .count();
                    FloorBoard board = new FloorBoard();
                    board.setFloorNo(first.getFloorNo());
                    board.setFloorLabel(first.getFloorLabel());
                    board.setLabel(floorLabel(first.getFloorNo()));
                    board.setSummary(usable + " / " + floorRooms.size() + " 可用");
                    board.setRows((int) Math.max(1, Math.ceil(floorRooms.size() / 4.0)));
                    board.setActiveCount(active);
                    board.setRooms(floorRooms);
                    return board;
                })
                .sorted(Comparator.comparing(FloorBoard::getFloorNo, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private String floorKey(RoomCard room) {
        Integer floorNo = room.getFloorNo();
        return floorNo == null ? "unknown" : String.valueOf(floorNo);
    }

    private List<FocusItem> focusItems(List<RoomCard> rooms) {
        return rooms.stream()
                .sorted(Comparator
                        .comparingInt((RoomCard item) -> focusWeight(item.getStatus()))
                        .thenComparing(RoomCard::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(RoomCard::getVenueId, Comparator.nullsLast(Long::compareTo)))
                .limit(6)
                .map(room -> {
                    FocusItem item = new FocusItem();
                    item.setVenueId(room.getVenueId());
                    item.setRoomName(room.getName());
                    item.setStatus(room.getStatus());
                    item.setStatusLabel(room.getStatusLabel());
                    item.setTitle(room.getActivityName());
                    item.setDescription(room.getDescription());
                    item.setMeta(room.getPeople());
                    item.setTimeRange(room.getTimeRange());
                    item.setFloorLabel(room.getFloorLabel());
                    item.setOccurrenceId(room.getOccurrenceId());
                    return item;
                })
                .toList();
    }

    private int focusWeight(String status) {
        return switch (status) {
            case "ABNORMAL", "DISABLED" -> 0;
            case "UPCOMING" -> 1;
            case "RUNNING" -> 2;
            case "IDLE" -> 3;
            default -> 9;
        };
    }

    private RoomCard toRoomCard(Venue venue, List<ActivityOccurrence> occurrences, LocalDateTime now) {
        List<ActivityOccurrence> sorted = occurrences.stream()
                .sorted(Comparator.comparing(ActivityOccurrence::getStartTime))
                .toList();

        ActivityOccurrence current = sorted.stream()
                .filter(item -> !now.isBefore(item.getStartTime()) && now.isBefore(item.getEndTime()))
                .findFirst()
                .orElse(null);
        ActivityOccurrence next = sorted.stream()
                .filter(item -> item.getStartTime().isAfter(now))
                .filter(item -> LIVE_STATUSES.contains(safeStatus(item)))
                .findFirst()
                .orElse(null);
        ActivityOccurrence attention = sorted.stream()
                .filter(item -> ATTENTION_STATUSES.contains(safeStatus(item)))
                .findFirst()
                .orElse(null);

        String status;
        ActivityOccurrence displayOccurrence = null;
        if (!isVenueEnabled(venue)) {
            status = "DISABLED";
        } else if (current != null && LIVE_STATUSES.contains(safeStatus(current))) {
            status = "RUNNING";
            displayOccurrence = current;
        } else if (current != null && ATTENTION_STATUSES.contains(safeStatus(current))) {
            status = "ABNORMAL";
            displayOccurrence = current;
        } else if (next != null) {
            status = "UPCOMING";
            displayOccurrence = next;
        } else if (attention != null) {
            status = "ABNORMAL";
            displayOccurrence = attention;
        } else {
            status = "IDLE";
        }

        RoomCard card = new RoomCard();
        card.setVenueId(venue.getId());
        card.setName(venue.getName());
        card.setBuildingId(venue.getBuildingId());
        card.setBuildingName(venue.getBuildingName());
        card.setFloorNo(venue.getFloorNo());
        card.setFloorLabel(resolveFloorLabel(venue));
        card.setRoomNo(venue.getRoomNo());
        card.setCapacity(venue.getCapacity());
        card.setStatus(status);
        card.setStatusLabel(statusLabel(status));
        card.setOccurrenceId(displayOccurrence == null ? null : displayOccurrence.getId());
        card.setActivityName(activityName(status, displayOccurrence));
        card.setDescription(description(status, displayOccurrence));
        card.setTimeRange(timeRange(displayOccurrence));
        card.setOccupied(occupied(status, displayOccurrence));
        card.setPeople(people(status, venue, displayOccurrence));
        card.setStartTime(displayOccurrence == null ? null : displayOccurrence.getStartTime());
        return card;
    }

    private boolean isVenueEnabled(Venue venue) {
        return venue.getStatus() == null || venue.getStatus() == 1;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ALL";
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        return FILTER_ORDER.contains(normalized) ? normalized : "ALL";
    }

    private String safeStatus(ActivityOccurrence occurrence) {
        return occurrence.getOccurrenceStatus() == null ? "" : occurrence.getOccurrenceStatus().trim().toUpperCase(Locale.ROOT);
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "RUNNING" -> "进行中";
            case "UPCOMING" -> "即将开始";
            case "IDLE" -> "空闲";
            case "DISABLED" -> "停用";
            case "ABNORMAL" -> "异常";
            default -> "全部";
        };
    }

    private String floorLabel(Integer floorNo) {
        if (floorNo == null) {
            return "未分层";
        }
        return switch (floorNo) {
            case 1 -> "服务接待层";
            case 2 -> "培训与排练层";
            case 3 -> "主要活动层";
            default -> "活动空间";
        };
    }

    private String resolveFloorLabel(Venue venue) {
        if (venue.getFloorLabel() != null && !venue.getFloorLabel().isBlank()) {
            return venue.getFloorLabel();
        }
        return venue.getFloorNo() == null ? "未分层" : venue.getFloorNo() + "F";
    }

    private String activityName(String status, ActivityOccurrence occurrence) {
        if (occurrence != null && occurrence.getTitle() != null && !occurrence.getTitle().isBlank()) {
            return occurrence.getTitle();
        }
        return switch (status) {
            case "DISABLED" -> "场地停用";
            case "ABNORMAL" -> "需要处理";
            default -> "暂无活动";
        };
    }

    private String description(String status, ActivityOccurrence occurrence) {
        if (occurrence != null && occurrence.getCancelReason() != null && !occurrence.getCancelReason().isBlank()) {
            return occurrence.getCancelReason();
        }
        if (occurrence != null && occurrence.getNotice() != null && !occurrence.getNotice().isBlank()) {
            return occurrence.getNotice();
        }
        return switch (status) {
            case "RUNNING" -> "当前正在使用";
            case "UPCOMING" -> "稍后开始";
            case "IDLE" -> "可预约 / 可临时使用";
            case "DISABLED" -> "场地已停用";
            case "ABNORMAL" -> "需工作人员确认";
            default -> "";
        };
    }

    private String timeRange(ActivityOccurrence occurrence) {
        if (occurrence == null || occurrence.getStartTime() == null || occurrence.getEndTime() == null) {
            return "";
        }
        return occurrence.getStartTime().format(TIME_FORMATTER) + "-" + occurrence.getEndTime().format(TIME_FORMATTER);
    }

    private Integer occupied(String status, ActivityOccurrence occurrence) {
        if (occurrence == null || (!"RUNNING".equals(status) && !"UPCOMING".equals(status))) {
            return null;
        }
        return occurrence.getCapacityBooked() == null ? 0 : occurrence.getCapacityBooked();
    }

    private String people(String status, Venue venue, ActivityOccurrence occurrence) {
        if ("DISABLED".equals(status) || "ABNORMAL".equals(status)) {
            return "--";
        }
        int total = occurrence != null && occurrence.getCapacityTotal() != null
                ? occurrence.getCapacityTotal()
                : (venue.getCapacity() == null ? 0 : venue.getCapacity());
        int booked = occurrence != null && occurrence.getCapacityBooked() != null ? occurrence.getCapacityBooked() : 0;
        return total > 0 ? booked + "/" + total : String.valueOf(booked);
    }

    @Data
    public static class OverviewResponse {
        private LocalDateTime updatedAt;
        private Long selectedBuildingId;
        private String selectedBuildingName;
        private String selectedStatus;
        private List<BuildingOption> buildings = List.of();
        private List<StatusFilterItem> statusFilters = List.of();
        private OverviewMetrics metrics = new OverviewMetrics();
        private List<FloorBoard> floors = List.of();
        private List<FocusItem> focusItems = List.of();
    }

    @Data
    public static class BuildingOption {
        private Long id;
        private String code;
        private String name;
        private Integer status;
        private Integer floorCount;
        private long venueCount;
        private long activeVenueCount;
        private String summary;
    }

    @Data
    public static class StatusFilterItem {
        private String key;
        private String label;
        private long count;
    }

    @Data
    public static class OverviewMetrics {
        private long openVenueCount;
        private long runningVenueCount;
        private long upcomingVenueCount;
        private long abnormalVenueCount;
        private long totalPeople;
    }

    @Data
    public static class FloorBoard {
        private Integer floorNo;
        private String floorLabel;
        private String label;
        private String summary;
        private int rows;
        private long activeCount;
        private List<RoomCard> rooms = List.of();
    }

    @Data
    public static class RoomCard {
        private Long venueId;
        private String name;
        private Long buildingId;
        private String buildingName;
        private Integer floorNo;
        private String floorLabel;
        private String roomNo;
        private Integer capacity;
        private String status;
        private String statusLabel;
        private Long occurrenceId;
        private String activityName;
        private String description;
        private String timeRange;
        private Integer occupied;
        private String people;
        private LocalDateTime startTime;
    }

    @Data
    public static class FocusItem {
        private Long venueId;
        private String roomName;
        private String status;
        private String statusLabel;
        private String title;
        private String description;
        private String meta;
        private String timeRange;
        private String floorLabel;
        private Long occurrenceId;
    }
}
