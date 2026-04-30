package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.AdminUser;
import com.olderadmin.model.Reservation;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.security.RequirePermission;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.util.CsvExportUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationRepository reservationRepository;
    private final AdminUserRepository adminUserRepository;
    private final VenueRepository venueRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    public ReservationController(ReservationRepository reservationRepository,
                                 AdminUserRepository adminUserRepository,
                                 VenueRepository venueRepository,
                                 OperationLogService operationLogService,
                                 RequestSourceResolver requestSourceResolver) {
        this.reservationRepository = reservationRepository;
        this.adminUserRepository = adminUserRepository;
        this.venueRepository = venueRepository;
        this.operationLogService = operationLogService;
        this.requestSourceResolver = requestSourceResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Reservation>> list(@RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "10") int size,
                                                       @RequestParam(defaultValue = "") String keyword,
                                                       @RequestParam(defaultValue = "") String status,
                                                       @RequestParam(required = false) Long venueId,
                                                       @RequestParam(defaultValue = "") String phone,
                                                       @RequestParam(defaultValue = "") String activityName,
                                                       @RequestParam(defaultValue = "") String reservationDate,
                                                       @RequestParam(defaultValue = "") String submitDateStart,
                                                       @RequestParam(defaultValue = "") String submitDateEnd,
                                                       @RequestParam(defaultValue = "") String startTimeFrom,
                                                       @RequestParam(defaultValue = "") String startTimeTo) {
        ReservationQuery query = new ReservationQuery();
        query.setKeyword(keyword);
        query.setStatus(status);
        query.setVenueId(venueId);
        query.setPhone(phone);
        query.setActivityName(activityName);
        query.setReservationDate(reservationDate);
        query.setSubmitDateStart(submitDateStart);
        query.setSubmitDateEnd(submitDateEnd);
        query.setStartTimeFrom(startTimeFrom);
        query.setStartTimeTo(startTimeTo);

        List<Reservation> filtered = filterReservations(buildEnrichedReservations(), query);
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<Reservation> detail(@PathVariable Long id) {
        Reservation reservation = reservationRepository.findById(id).orElseThrow(() -> new BizException("预约记录不存在"));
        enrichReservation(reservation, buildUserMap(), buildVenueMap());
        return ApiResponse.ok(reservation);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Reservation> create(@RequestBody Reservation request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        if (request.getParticipants() == null || request.getParticipants() <= 0) {
            request.setParticipants(1);
        }
        if (request.getStartTime() == null) {
            request.setStartTime(LocalDateTime.now().plusDays(1));
        }
        if (request.getEndTime() == null) {
            request.setEndTime(request.getStartTime().plusHours(2));
        }
        validateReservationRequest(request);
        SessionStats stats = calculateSessionStats(request);
        Venue venue = venueRepository.findById(request.getVenueId()).orElseThrow(() -> new BizException("场地不存在"));
        int projectedApproved = stats.getApprovedParticipants() + request.getParticipants();
        if (projectedApproved <= venue.getCapacity()) {
            request.setStatus("APPROVED");
            request.setRejectReason(null);
        } else {
            request.setStatus("REJECTED");
            request.setRejectReason("活动名额已满，系统自动驳回");
        }
        Reservation saved = reservationRepository.save(request);
        enrichReservation(saved, buildUserMap(), buildVenueMap());
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "预约管理", "新增预约", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(buildReservationTarget(saved), "list", saved.getRejectReason(), buildReservationExtra(saved)));
        String message = "APPROVED".equals(saved.getStatus()) ? "预约成功，系统自动通过" : "活动名额已满，系统自动驳回";
        return ApiResponse.ok(message, saved);
    }

    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Reservation> approve(@PathVariable Long id) {
        throw new BizException("系统已启用自动通过策略，不再支持人工通过");
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Reservation> reject(@PathVariable Long id, @RequestBody RejectRequest request, HttpServletRequest httpServletRequest) {
        Reservation reservation = reservationRepository.findById(id).orElseThrow(() -> new BizException("预约记录不存在"));
        if ("REJECTED".equals(reservation.getStatus())) {
            throw new BizException("该预约已是驳回状态");
        }
        reservation.setStatus("REJECTED");
        reservation.setRejectReason((request.getReason() == null || request.getReason().isBlank()) ? "管理员驳回" : request.getReason());
        Reservation saved = reservationRepository.save(reservation);
        enrichReservation(saved, buildUserMap(), buildVenueMap());
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "预约管理", "驳回预约", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(buildReservationTarget(saved), "detail", saved.getRejectReason(), buildReservationExtra(saved)));
        return ApiResponse.ok(saved);
    }

    @PostMapping("/batch-approve")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Map<String, Integer>> batchApprove(@RequestBody BatchRequest request) {
        throw new BizException("系统已启用自动通过策略，不再支持批量通过");
    }

    @PostMapping("/batch-reject")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Map<String, Integer>> batchReject(@RequestBody BatchRejectRequest request, HttpServletRequest httpServletRequest) {
        int successCount = 0;
        int skippedCount = 0;
        for (Long id : request.getIds()) {
            Reservation reservation = reservationRepository.findById(id).orElse(null);
            if (reservation == null || "REJECTED".equals(reservation.getStatus())) {
                skippedCount++;
                continue;
            }
            reservation.setStatus("REJECTED");
            reservation.setRejectReason((request.getReason() == null || request.getReason().isBlank()) ? "管理员批量驳回" : request.getReason());
            reservationRepository.save(reservation);
            successCount++;
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "预约管理", "批量驳回预约", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("reservations", "list", request.getReason(), "success=" + successCount + ";skipped=" + skippedCount));
        return ApiResponse.ok("批量驳回完成", Map.of("successCount", successCount, "skippedCount", skippedCount));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    @RequirePermission("RESERVATION_EXPORT")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String keyword,
                                         @RequestParam(defaultValue = "") String status,
                                         @RequestParam(required = false) Long venueId,
                                         @RequestParam(defaultValue = "") String phone,
                                         @RequestParam(defaultValue = "") String activityName,
                                         @RequestParam(defaultValue = "") String reservationDate,
                                         @RequestParam(defaultValue = "") String submitDateStart,
                                         @RequestParam(defaultValue = "") String submitDateEnd,
                                         @RequestParam(defaultValue = "") String startTimeFrom,
                                         @RequestParam(defaultValue = "") String startTimeTo,
                                         HttpServletRequest httpServletRequest) {
        ReservationQuery query = new ReservationQuery();
        query.setKeyword(keyword);
        query.setStatus(status);
        query.setVenueId(venueId);
        query.setPhone(phone);
        query.setActivityName(activityName);
        query.setReservationDate(reservationDate);
        query.setSubmitDateStart(submitDateStart);
        query.setSubmitDateEnd(submitDateEnd);
        query.setStartTimeFrom(startTimeFrom);
        query.setStartTimeTo(startTimeTo);

        List<Reservation> rows = filterReservations(buildEnrichedReservations(), query);
        StringBuilder builder = new StringBuilder();
        builder.append("ID,预约人,手机号,活动名称,场地,场地位置,已通过人数,待审核人数,最大容纳人数,剩余名额,活动开始时间,活动结束时间,提交时间,预约状态,驳回原因\n");
        for (Reservation row : rows) {
            builder.append(CsvExportUtil.csvEscape(row.getId())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getUserName())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getUserPhone())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getActivityName())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getVenueName())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getVenueLocation())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getApprovedParticipants())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getPendingParticipants())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getVenueCapacity())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getApprovableCapacity())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getStartTime())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getEndTime())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getSubmitTime())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getStatus())).append(',')
                    .append(CsvExportUtil.csvEscape(row.getRejectReason())).append('\n');
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "预约管理", "导出预约记录", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("reservations", "export", null, buildReservationExportFilters(query)));
        return CsvExportUtil.csvResponse("reservations", builder.toString());
    }

    private String buildReservationExportFilters(ReservationQuery query) {
        List<String> filters = new java.util.ArrayList<>();
        addFilter(filters, "keyword", query.getKeyword());
        addFilter(filters, "status", query.getStatus());
        addFilter(filters, "venueId", query.getVenueId());
        addFilter(filters, "phone", maskPhone(query.getPhone()));
        addFilter(filters, "activityName", query.getActivityName());
        addFilter(filters, "reservationDate", query.getReservationDate());
        addFilter(filters, "submitDateStart", query.getSubmitDateStart());
        addFilter(filters, "submitDateEnd", query.getSubmitDateEnd());
        addFilter(filters, "startTimeFrom", query.getStartTimeFrom());
        addFilter(filters, "startTimeTo", query.getStartTimeTo());
        return filters.isEmpty() ? "filters=none" : String.join(";", filters);
    }

    private void addFilter(List<String> filters, String key, Object value) {
        if (value == null) {
            return;
        }
        String text = String.valueOf(value).trim();
        if (!text.isEmpty()) {
            filters.add(key + "=" + text);
        }
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return phone;
        }
        String digits = phone.trim();
        if (digits.length() < 7) {
            return digits;
        }
        return digits.substring(0, 3) + "****" + digits.substring(digits.length() - 4);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Reservation reservation = reservationRepository.findById(id).orElseThrow(() -> new BizException("预约记录不存在"));
        enrichReservation(reservation, buildUserMap(), buildVenueMap());
        reservationRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String operator = SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
        operationLogService.save(operator, "预约管理", "删除预约", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(buildReservationTarget(reservation), "list", null, buildReservationExtra(reservation)));
        return ApiResponse.ok("删除成功", null);
    }

    private String buildReservationTarget(Reservation reservation) {
        return reservation.getActivityName() + "(" + reservation.getId() + ")";
    }

    private String buildReservationExtra(Reservation reservation) {
        return String.join(";", java.util.List.of(
                "status=" + reservation.getStatus(),
                "venue=" + (reservation.getVenueName() == null ? reservation.getVenueId() : reservation.getVenueName()),
                "participants=" + reservation.getParticipants()
        ));
    }

    @GetMapping("/calendar")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<Reservation>> calendar(@RequestParam(required = false) Long venueId,
                                                   @RequestParam String month) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new BizException("month 参数格式应为 YYYY-MM");
        }
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();
        List<Reservation> records = venueId == null
                ? reservationRepository.findByStartTimeBetweenOrderByStartTimeAsc(start, end)
                : reservationRepository.findByVenueIdAndStartTimeBetweenOrderByStartTimeAsc(venueId, start, end);
        List<Reservation> enriched = records.stream().sorted(Comparator.comparing(Reservation::getStartTime)).toList();
        Map<Long, AdminUser> userMap = buildUserMap();
        Map<Long, Venue> venueMap = buildVenueMap();
        for (Reservation record : enriched) {
            enrichReservation(record, userMap, venueMap);
        }
        return ApiResponse.ok(enriched);
    }

    private List<Reservation> buildEnrichedReservations() {
        List<Reservation> records = reservationRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        Map<Long, AdminUser> userMap = buildUserMap();
        Map<Long, Venue> venueMap = buildVenueMap();
        for (Reservation record : records) {
            enrichReservation(record, userMap, venueMap);
        }
        return records;
    }

    private Map<Long, AdminUser> buildUserMap() {
        Map<Long, AdminUser> map = new HashMap<>();
        for (AdminUser user : adminUserRepository.findAll()) {
            map.put(user.getId(), user);
        }
        return map;
    }

    private Map<Long, Venue> buildVenueMap() {
        Map<Long, Venue> map = new HashMap<>();
        for (Venue venue : venueRepository.findAll()) {
            map.put(venue.getId(), venue);
        }
        return map;
    }

    private void enrichReservation(Reservation record, Map<Long, AdminUser> userMap, Map<Long, Venue> venueMap) {
        AdminUser user = userMap.get(record.getUserId());
        Venue venue = venueMap.get(record.getVenueId());
        SessionStats stats = calculateSessionStats(record);
        record.setUserName(user == null ? "未知用户" : user.getRealName());
        record.setUserPhone(user == null ? "" : user.getPhone());
        record.setVenueName(venue == null ? "未知场地" : venue.getName());
        record.setVenueLocation(venue == null ? "" : venue.getLocation());
        record.setVenueCapacity(venue == null ? 0 : venue.getCapacity());
        record.setReservedParticipants(stats.getApprovedParticipants());
        record.setApprovedParticipants(stats.getApprovedParticipants());
        record.setPendingParticipants(stats.getPendingParticipants());
        int remainingByApproved = Math.max((record.getVenueCapacity() == null ? 0 : record.getVenueCapacity()) - stats.getApprovedParticipants(), 0);
        record.setRemainingCapacity(remainingByApproved);
        record.setApprovableCapacity(remainingByApproved);
        record.setSubmitTime(record.getCreatedAt());
    }

    private SessionStats calculateSessionStats(Reservation reservation) {
        List<Reservation> sameSessionReservations = reservationRepository.findByVenueIdAndActivityNameAndStartTimeAndEndTime(
                reservation.getVenueId(),
                reservation.getActivityName(),
                reservation.getStartTime(),
                reservation.getEndTime()
        );
        int approvedParticipants = sameSessionReservations.stream()
                .filter(item -> "APPROVED".equals(item.getStatus()))
                .map(Reservation::getParticipants)
                .filter(value -> value != null)
                .reduce(0, Integer::sum);
        int pendingParticipants = sameSessionReservations.stream()
                .filter(item -> "PENDING".equals(item.getStatus()))
                .map(Reservation::getParticipants)
                .filter(value -> value != null)
                .reduce(0, Integer::sum);
        int submittedParticipants = approvedParticipants + pendingParticipants;
        return new SessionStats(submittedParticipants, approvedParticipants, pendingParticipants);
    }

    private List<Reservation> filterReservations(List<Reservation> records, ReservationQuery query) {
        return records.stream()
                .filter(item -> query.getKeyword().isBlank()
                        || contains(item.getActivityName(), query.getKeyword())
                        || contains(item.getUserName(), query.getKeyword())
                        || contains(item.getUserPhone(), query.getKeyword())
                        || contains(item.getVenueName(), query.getKeyword()))
                .filter(item -> query.getStatus().isBlank() || query.getStatus().equalsIgnoreCase(item.getStatus()))
                .filter(item -> query.getVenueId() == null || query.getVenueId().equals(item.getVenueId()))
                .filter(item -> query.getPhone().isBlank() || contains(item.getUserPhone(), query.getPhone()))
                .filter(item -> query.getActivityName().isBlank() || contains(item.getActivityName(), query.getActivityName()))
                .filter(item -> query.getReservationDate().isBlank() || matchesDate(item.getStartTime(), query.getReservationDate()))
                .filter(item -> query.getSubmitDateStart().isBlank() || notBeforeDate(item.getSubmitTime(), query.getSubmitDateStart()))
                .filter(item -> query.getSubmitDateEnd().isBlank() || notAfterDate(item.getSubmitTime(), query.getSubmitDateEnd()))
                .filter(item -> query.getStartTimeFrom().isBlank() || notBeforeTime(item.getStartTime(), query.getStartTimeFrom()))
                .filter(item -> query.getStartTimeTo().isBlank() || notAfterTime(item.getStartTime(), query.getStartTimeTo()))
                .toList();
    }

    private void validateReservationRequest(Reservation request) {
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BizException("结束时间必须晚于开始时间");
        }
        if (request.getVenueId() == null) {
            throw new BizException("请选择预约场地");
        }
        Venue venue = venueRepository.findById(request.getVenueId()).orElseThrow(() -> new BizException("场地不存在"));
        if (request.getParticipants() == null || request.getParticipants() <= 0) {
            throw new BizException("预约人数必须大于 0");
        }
        if (request.getParticipants() > venue.getCapacity()) {
            throw new BizException("预约人数超过场地最大容纳人数");
        }
        validateVenueSessionConflict(request);
    }

    private void validateForApproval(Reservation reservation) {
        Venue venue = venueRepository.findById(reservation.getVenueId()).orElseThrow(() -> new BizException("场地不存在"));
        validateVenueSessionConflict(reservation);
        SessionStats stats = calculateSessionStats(reservation);
        int currentParticipants = reservation.getParticipants() == null ? 0 : reservation.getParticipants();
        int projectedApproved = stats.getApprovedParticipants() + currentParticipants;
        if (projectedApproved > venue.getCapacity()) {
            throw new BizException("通过后将超过场地容量上限（" + projectedApproved + "/" + venue.getCapacity() + "），请驳回或调整预约人数");
        }
    }

    private void validateVenueSessionConflict(Reservation reservation) {
        List<Reservation> overlapping = reservationRepository.findByVenueIdAndStartTimeLessThanAndEndTimeGreaterThan(
                reservation.getVenueId(),
                reservation.getEndTime(),
                reservation.getStartTime()
        );
        boolean hasDifferentSession = overlapping.stream()
                .filter(item -> !"REJECTED".equals(item.getStatus()))
                .filter(item -> reservation.getId() == null || !item.getId().equals(reservation.getId()))
                .anyMatch(item -> !sameSession(item, reservation));
        if (hasDifferentSession) {
            throw new BizException("该场地该时段已存在其他活动，不可重复预约");
        }
    }

    private boolean sameSession(Reservation left, Reservation right) {
        return left.getVenueId().equals(right.getVenueId())
                && safeEquals(left.getActivityName(), right.getActivityName())
                && left.getStartTime().equals(right.getStartTime())
                && left.getEndTime().equals(right.getEndTime());
    }

    private boolean safeEquals(String left, String right) {
        return left == null ? right == null : left.equals(right);
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private boolean matchesDate(LocalDateTime dateTime, String expectedDate) {
        return dateTime != null && dateTime.toLocalDate().equals(LocalDate.parse(expectedDate));
    }

    private boolean notBeforeDate(LocalDateTime dateTime, String date) {
        return dateTime != null && !dateTime.toLocalDate().isBefore(LocalDate.parse(date));
    }

    private boolean notAfterDate(LocalDateTime dateTime, String date) {
        return dateTime != null && !dateTime.toLocalDate().isAfter(LocalDate.parse(date));
    }

    private boolean notBeforeTime(LocalDateTime dateTime, String time) {
        return dateTime != null && !dateTime.toLocalTime().isBefore(java.time.LocalTime.parse(time));
    }

    private boolean notAfterTime(LocalDateTime dateTime, String time) {
        return dateTime != null && !dateTime.toLocalTime().isAfter(java.time.LocalTime.parse(time));
    }

    private PageResponse<Reservation> paginate(List<Reservation> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<Reservation> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Reservation>builder().records(records).total(source.size()).page(page).size(size).build();
    }

    @Data
    public static class RejectRequest {
        private String reason;
    }

    @Data
    public static class BatchRequest {
        private List<Long> ids;
    }

    @Data
    public static class BatchRejectRequest {
        private List<Long> ids;
        private String reason;
    }

    @Data
    public static class ReservationQuery {
        private String keyword = "";
        private String status = "";
        private Long venueId;
        private String phone = "";
        private String activityName = "";
        private String reservationDate = "";
        private String submitDateStart = "";
        private String submitDateEnd = "";
        private String startTimeFrom = "";
        private String startTimeTo = "";
    }

    @Data
    private static class SessionStats {
        private final int reservedParticipants;
        private final int approvedParticipants;
        private final int pendingParticipants;
    }
}
