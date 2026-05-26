package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.activity.ActivityTemplateQuery;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBookingRule;
import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.ActivityBookingLog;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.model.ActivityOccurrenceStockLog;
import com.olderadmin.model.ActivityPlan;
import com.olderadmin.model.ActivityPlanRecurrence;
import com.olderadmin.model.ActivityTemplate;
import com.olderadmin.model.ActivityTimetableSlot;
import com.olderadmin.model.ActivityTimetableTemplate;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.Venue;
import com.olderadmin.model.VenueBlock;
import com.olderadmin.model.WechatBookingReminderPreference;
import com.olderadmin.repository.ActivityBookingLogRepository;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.ActivityOccurrenceStockLogRepository;
import com.olderadmin.repository.ActivityPlanRecurrenceRepository;
import com.olderadmin.repository.ActivityPlanRepository;
import com.olderadmin.repository.ActivityTemplateRepository;
import com.olderadmin.repository.VenueBlockRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.repository.WechatBookingReminderPreferenceRepository;
import com.olderadmin.security.SecurityUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.criteria.Predicate;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ActivityScheduleService {

    private static final List<String> USER_VISIBLE_OCCURRENCE_STATUSES = List.of("PUBLISHED", "FULL");
    private static final List<String> CONFLICT_OCCURRENCE_STATUSES = List.of("DRAFT", "PUBLISHED", "FULL", "LOCKED");
    private static final Set<String> PLAN_PUBLISH_STATUSES = Set.of("DRAFT", "PUBLISHED", "OFFLINE");
    private static final Set<String> PLAN_STATUSES = Set.of("ACTIVE", "PAUSED", "CANCELLED", "FINISHED");
    private static final Set<String> MANUAL_PLAN_STATUS_TRANSITIONS = Set.of("ACTIVE", "PAUSED", "CANCELLED");
    private static final Set<String> MANAGEABLE_OCCURRENCE_STATUSES = Set.of("DRAFT", "PUBLISHED", "FULL", "LOCKED");
    private static final List<String> ACTIVE_BOOKING_STATUSES = List.of("BOOKED", "WAITING");
    private static final List<String> EXISTING_BOOKING_STATUSES = List.of("BOOKED", "WAITING", "CHECKED_IN");
    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_COMPACT = DateTimeFormatter.ofPattern("HHmmss");

    private final ActivityTemplateRepository activityTemplateRepository;
    private final ActivityPlanRepository activityPlanRepository;
    private final ActivityPlanRecurrenceRepository activityPlanRecurrenceRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final ActivityBookingRepository activityBookingRepository;
    private final ActivityBookingLogRepository activityBookingLogRepository;
    private final ActivityOccurrenceStockLogRepository activityOccurrenceStockLogRepository;
    private final ActivityBookingRuleService activityBookingRuleService;
    private final ActivityBookingRequestService activityBookingRequestService;
    private final ActivityBookingStockService activityBookingStockService;
    private final ActivityTimetableTemplateService activityTimetableTemplateService;
    private final QrCodeTicketService qrCodeTicketService;
    private final WechatBookingReminderPreferenceRepository wechatBookingReminderPreferenceRepository;
    private final VenueRepository venueRepository;
    private final VenueBlockRepository venueBlockRepository;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final Map<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public PageResponse<ActivityTemplate> listTemplates(ActivityTemplateQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.currentPage(), 1) - 1,
                Math.max(query.currentPageSize(), 1),
                Sort.by(Sort.Direction.DESC, "status", "id"));
        Page<ActivityTemplate> templatePage = activityTemplateRepository.findAll(buildTemplateSpecification(query), pageable);
        return PageResponse.from(templatePage);
    }

    @Transactional
    public ActivityTemplate createTemplate(TemplateCommand command) {
        ActivityTemplate entity = new ActivityTemplate();
        applyTemplate(entity, command, null);
        return activityTemplateRepository.save(entity);
    }

    @Transactional
    public ActivityTemplate updateTemplate(Long id, TemplateCommand command) {
        ActivityTemplate entity = activityTemplateRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_TEMPLATE_NOT_FOUND, "活动模板不存在"));
        applyTemplate(entity, command, id);
        return activityTemplateRepository.save(entity);
    }

    @Transactional
    public ActivityTemplate deleteTemplate(Long id) {
        ActivityTemplate entity = activityTemplateRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_TEMPLATE_NOT_FOUND, "活动模板不存在"));
        if (activityPlanRepository.existsByTemplateId(id) || activityOccurrenceRepository.existsByTemplateId(id)) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_PLAN_TEMPLATE_REFERENCED, "活动模板已被计划引用，不可删除");
        }
        activityTemplateRepository.delete(entity);
        return entity;
    }

    public ConflictCheckResult conflictCheck(ConflictCheckCommand command) {
        applyTimetableSlot(command);
        ConflictCheckResult result = new ConflictCheckResult();
        List<CandidateSlot> candidates = buildCandidateSlots(command);
        result.setPreviewCount(candidates.size());
        for (CandidateSlot candidate : candidates) {
            result.getPreviewItems().add(buildPreviewItem(candidate));
            result.getConflicts().addAll(findConflicts(candidate, command.getInstructorName(), null));
        }
        result.setConflictCount(result.getConflicts().size());
        return result;
    }

    @Transactional
    public PlanCreateResult createOneOff(OneOffPlanCommand command) {
        validateClientRequestId(command.getClientRequestId());
        ConflictCheckCommand conflictCommand = new ConflictCheckCommand();
        conflictCommand.setMode("ONE_OFF");
        conflictCommand.setTemplateId(command.getTemplateId());
        conflictCommand.setTitle(command.getTitle());
        conflictCommand.setVenueId(command.getVenueId());
        conflictCommand.setStartTime(command.getStartTime());
        conflictCommand.setEndTime(command.getEndTime());
        conflictCommand.setInstructorName(command.getInstructorName());
        ConflictCheckResult conflict = conflictCheck(conflictCommand);
        if (!conflict.getConflicts().isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_PLAN_TIME_CONFLICT, "排课冲突，请先处理冲突后再保存");
        }

        ActivityTemplate template = requireTemplate(command.getTemplateId());
        Venue venue = requireVenue(command.getVenueId(), false);
        ActivityBookingRule bookingRule = resolveEffectiveBookingRule(command.getBookingRuleId(), template, "活动计划");
        ActivityPlan plan = buildPlanForOneOff(command, template, venue, bookingRule);
        ActivityPlan savedPlan = activityPlanRepository.save(plan);

        ActivityOccurrence occurrence = buildOccurrence(savedPlan, template, venue, command.getStartTime(), command.getEndTime());
        occurrence.setSourceType("MANUAL");
        ActivityOccurrence savedOccurrence = activityOccurrenceRepository.save(occurrence);
        refreshOccurrenceStock(savedOccurrence);
        invalidateWeekCache(savedOccurrence.getOccurrenceDate(), savedOccurrence.getVenueId());
        return buildPlanResult(savedPlan, List.of(savedOccurrence), 0);
    }

    @Transactional
    public PlanCreateResult createRecurring(RecurringPlanCommand command) {
        validateClientRequestId(command.getClientRequestId());
        ActivityTimetableSlot timetableSlot = applyTimetableSlot(command);
        ActivityTemplate template = requireTemplate(command.getTemplateId());
        Venue venue = requireVenue(command.getVenueId(), true);
        ConflictCheckCommand conflictCommand = new ConflictCheckCommand();
        conflictCommand.setMode("RECURRING");
        conflictCommand.setTemplateId(command.getTemplateId());
        conflictCommand.setTitle(command.getTitle());
        conflictCommand.setVenueId(command.getVenueId());
        conflictCommand.setTimetableTemplateId(command.getTimetableTemplateId());
        conflictCommand.setTimetableSlotId(command.getTimetableSlotId());
        conflictCommand.setStartDate(command.getStartDate());
        conflictCommand.setEndDate(command.getEndDate());
        conflictCommand.setStartClock(command.getStartClock());
        conflictCommand.setEndClock(command.getEndClock());
        conflictCommand.setInstructorName(command.getInstructorName());
        conflictCommand.setDaysOfWeek(command.getDaysOfWeek());
        ConflictCheckResult conflict = conflictCheck(conflictCommand);
        Map<String, ConflictItem> conflictMap = conflict.getConflicts().stream()
                .collect(Collectors.toMap(item -> conflictSlotKey(item.getStartTime(), item.getEndTime()), item -> item, (left, right) -> left, LinkedHashMap::new));
        if (!conflictMap.isEmpty() && !Boolean.TRUE.equals(command.getSkipConflicts())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_SKIP_CONFLICT_REQUIRED, "当前存在冲突，请先处理或显式跳过");
        }

        ActivityBookingRule bookingRule = resolveEffectiveBookingRule(command.getBookingRuleId(), template, "活动计划");
        ActivityPlan plan = buildPlanForRecurring(command, template, venue, bookingRule);
        applyTimetableSnapshot(plan, timetableSlot);
        ActivityPlan savedPlan = activityPlanRepository.save(plan);

        List<ActivityPlanRecurrence> recurrences = new ArrayList<>();
        for (Integer dayOfWeek : normalizeDays(command.getDaysOfWeek())) {
            ActivityPlanRecurrence recurrence = new ActivityPlanRecurrence();
            recurrence.setPlanId(savedPlan.getId());
            recurrence.setRecurrenceType("WEEKLY");
            recurrence.setDayOfWeek(dayOfWeek);
            recurrence.setIntervalWeeks(1);
            recurrence.setRecurrenceStartDate(command.getStartDate());
            recurrence.setRecurrenceEndDate(command.getEndDate());
            recurrences.add(recurrence);
        }
        activityPlanRecurrenceRepository.saveAll(recurrences);

        List<CandidateSlot> candidates = buildRecurringSlots(resolveTitle(command.getTitle(), template.getName()), command.getVenueId(),
                command.getStartDate(), command.getEndDate(),
                LocalTime.parse(command.getStartClock()), LocalTime.parse(command.getEndClock()), normalizeDays(command.getDaysOfWeek()));
        List<ActivityOccurrence> created = new ArrayList<>();
        int skippedCount = 0;
        for (CandidateSlot candidate : candidates) {
            if (conflictMap.containsKey(conflictSlotKey(candidate.getStartTime(), candidate.getEndTime()))) {
                skippedCount++;
                continue;
            }
            ActivityOccurrence occurrence = buildOccurrence(savedPlan, template, venue, candidate.getStartTime(), candidate.getEndTime());
            occurrence.setSourceType("RECURRING");
            created.add(activityOccurrenceRepository.save(occurrence));
        }
        for (ActivityOccurrence occurrence : created) {
            refreshOccurrenceStock(occurrence);
            invalidateWeekCache(occurrence.getOccurrenceDate(), occurrence.getVenueId());
        }
        return buildPlanResult(savedPlan, created, skippedCount);
    }

    public PageResponse<ActivityPlanSummary> listPlans(PlanQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<ActivityPlan> planPage = activityPlanRepository.findAll(buildPlanSpecification(query), pageable);
        List<ActivityPlan> plans = planPage.getContent();
        Map<Long, List<ActivityOccurrence>> occurrenceMap = loadOccurrenceMap(plans);
        return PageResponse.from(planPage.map(plan -> toPlanSummary(plan, occurrenceMap.getOrDefault(plan.getId(), List.of()))));
    }

    public ActivityPlanDetail getPlanDetail(Long planId) {
        ActivityPlan plan = requirePlan(planId);
        List<ActivityOccurrence> occurrences = activityOccurrenceRepository.findByPlanIdOrderByStartTimeAsc(planId);
        List<ActivityPlanRecurrence> recurrences = activityPlanRecurrenceRepository.findByPlanIdOrderByDayOfWeekAsc(planId);
        return buildPlanDetail(plan, occurrences, recurrences);
    }

    @Transactional
    public PlanMutationResult updatePlanPublishStatus(Long planId, PublishPlanCommand command) {
        ActivityPlan plan = requirePlan(planId);
        String targetPublishStatus = requirePlanPublishStatus(command.getPublishStatus());
        String currentPlanStatus = normalizePlanStatus(plan);
        String currentPublishStatus = normalizePublishStatus(plan);
        String remark = trimToNull(command.getRemark());
        if ("CANCELLED".equals(currentPlanStatus) || "FINISHED".equals(currentPlanStatus)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "当前计划状态不允许调整发布状态");
        }
        if (Objects.equals(currentPublishStatus, targetPublishStatus)) {
            if (remark != null) {
                plan.setRemark(remark);
                plan = activityPlanRepository.save(plan);
            }
            return buildPlanMutationResult(plan, currentPublishStatus, currentPlanStatus, 0, false);
        }
        plan.setPublishStatus(targetPublishStatus);
        if (remark != null) {
            plan.setRemark(remark);
        }
        ActivityPlan savedPlan = activityPlanRepository.save(plan);
        int affectedCount = syncPlanOccurrences(savedPlan, remark);
        return buildPlanMutationResult(savedPlan, currentPublishStatus, currentPlanStatus, affectedCount, true);
    }

    @Transactional
    public PlanMutationResult updatePlanStatus(Long planId, ChangePlanStatusCommand command) {
        ActivityPlan plan = requirePlan(planId);
        String targetPlanStatus = requireManualPlanStatus(command.getPlanStatus());
        String currentPlanStatus = normalizePlanStatus(plan);
        String currentPublishStatus = normalizePublishStatus(plan);
        String remark = trimToNull(command.getRemark());
        validatePlanStatusTransition(currentPlanStatus, targetPlanStatus);
        if (Objects.equals(currentPlanStatus, targetPlanStatus)) {
            if (remark != null) {
                plan.setRemark(remark);
                plan = activityPlanRepository.save(plan);
            }
            return buildPlanMutationResult(plan, currentPublishStatus, currentPlanStatus, 0, false);
        }
        plan.setPlanStatus(targetPlanStatus);
        plan.setLegacyStatus(targetPlanStatus);
        if (remark != null) {
            plan.setRemark(remark);
        }
        ActivityPlan savedPlan = activityPlanRepository.save(plan);
        int affectedCount = syncPlanOccurrences(savedPlan, remark);
        return buildPlanMutationResult(savedPlan, currentPublishStatus, currentPlanStatus, affectedCount, true);
    }

    public WeeklyTimetableResponse adminWeeklyTimetable(LocalDate weekStart, Long venueId, boolean includeCancelled) {
        LocalDate normalizedWeekStart = normalizeWeekStart(weekStart);
        String cacheKey = "activity:timetable:week:admin:" + normalizedWeekStart + ":" + (venueId == null ? "all" : venueId) + ":" + includeCancelled;
        WeeklyTimetableResponse cached = getCache(cacheKey, WeeklyTimetableResponse.class);
        if (cached != null) {
            return cached;
        }

        LocalDate weekEnd = normalizedWeekStart.plusDays(6);
        List<Venue> venues = loadTimetableVenues(venueId);
        List<ActivityOccurrence> occurrences = loadWeekOccurrences(normalizedWeekStart, weekEnd, venueId).stream()
                .filter(item -> includeCancelled || !"CANCELLED".equals(item.getOccurrenceStatus()))
                .sorted(Comparator.comparing(ActivityOccurrence::getVenueId)
                        .thenComparing(ActivityOccurrence::getStartTime))
                .toList();
        List<VenueBlock> blocks = loadWeekBlocks(normalizedWeekStart, weekEnd, venueId);

        WeeklyTimetableResponse response = new WeeklyTimetableResponse();
        response.setWeekStart(normalizedWeekStart);
        response.setWeekEnd(weekEnd);

        Map<Long, List<ActivityOccurrence>> grouped = occurrences.stream().collect(Collectors.groupingBy(ActivityOccurrence::getVenueId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, List<VenueBlock>> blockGrouped = blocks.stream().collect(Collectors.groupingBy(VenueBlock::getVenueId, LinkedHashMap::new, Collectors.toList()));
        for (Venue venue : venues) {
            VenueWeekRow venueRow = new VenueWeekRow();
            venueRow.setVenueId(venue.getId());
            venueRow.setVenueName(venue.getName());
            venueRow.setBuildingName(venue.getBuildingName());
            venueRow.setRoomNo(venue.getRoomNo());
            Map<LocalDate, DayScheduleRow> dayMap = new LinkedHashMap<>();
            for (int i = 0; i < 7; i++) {
                LocalDate date = normalizedWeekStart.plusDays(i);
                DayScheduleRow row = new DayScheduleRow();
                row.setDate(date);
                dayMap.put(date, row);
            }
            for (ActivityOccurrence occurrence : grouped.getOrDefault(venue.getId(), List.of())) {
                DayScheduleRow row = dayMap.get(occurrence.getOccurrenceDate());
                if (row == null) {
                    continue;
                }
                row.getItems().add(toTimetableItem(occurrence));
            }
            for (VenueBlock block : blockGrouped.getOrDefault(venue.getId(), List.of())) {
                appendBlockToDayMap(dayMap, block, normalizedWeekStart, weekEnd);
            }
            for (DayScheduleRow row : dayMap.values()) {
                row.getItems().sort(Comparator.comparing(TimetableItem::getStartTime, Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparing(TimetableItem::getEndTime, Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparing(TimetableItem::getItemType, Comparator.nullsLast(String::compareToIgnoreCase)));
            }
            venueRow.setDays(new ArrayList<>(dayMap.values()));
            response.getVenues().add(venueRow);
        }
        putCache(cacheKey, response, Duration.ofMinutes(10));
        return response;
    }

    public PageResponse<ActivityOccurrenceSummary> listOccurrences(OccurrenceQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.DESC, "startTime", "id"));
        Page<ActivityOccurrence> occurrencePage = activityOccurrenceRepository.findAll(buildOccurrenceSpecification(query), pageable);
        return PageResponse.from(occurrencePage.map(this::toOccurrenceSummary));
    }

    public ActivityOccurrenceDetail getOccurrenceDetail(Long occurrenceId) {
        ActivityOccurrence occurrence = requireOccurrence(occurrenceId);
        List<ActivityBooking> bookings = activityBookingRepository.findByOccurrenceIdAndBookingStatusInOrderByBookedAtAsc(
                occurrenceId, List.of("BOOKED", "WAITING", "CHECKED_IN", "CANCELLED"));
        ActivityOccurrenceDetail detail = buildOccurrenceDetail(occurrence, null);
        detail.setBookings(bookings.stream().map(this::toBookingSummary).toList());
        return detail;
    }

    @Transactional
    public OccurrenceCancelResult cancelOccurrence(Long occurrenceId, CancelOccurrenceCommand command) {
        ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        validateOccurrenceCancelable(occurrence);

        String previousStatus = occurrence.getOccurrenceStatus();
        String cancelReason = trimToNull(command.getCancelReason());
        LocalDateTime now = LocalDateTime.now();
        List<ActivityBooking> activeBookings = activityBookingRepository.findByOccurrenceIdAndBookingStatusInOrderByBookedAtAsc(
                occurrenceId, ACTIVE_BOOKING_STATUSES);
        int affectedBookingCount = activeBookings.size();
        String operatorName = currentOperatorName();
        Long operatorId = currentOperatorId();
        for (ActivityBooking booking : activeBookings) {
            booking.setBookingStatus("CANCELLED");
            booking.setCancelledAt(now);
            booking.setCancelReason(cancelReason);
            saveBookingLog(booking, "CANCEL", "ADMIN", operatorId, operatorName, cancelReason);
        }
        if (!activeBookings.isEmpty()) {
            activityBookingRepository.saveAll(activeBookings);
            qrCodeTicketService.invalidateBookingCodes(activeBookings.stream().map(ActivityBooking::getId).toList(),
                    "OCCURRENCE_CANCELLED");
        }

        occurrence.setOccurrenceStatus("CANCELLED");
        occurrence.setCancelReason(cancelReason);
        occurrence.setCapacityBooked(0);
        occurrence.setWaitingCount(0);
        ActivityOccurrence savedOccurrence = activityOccurrenceRepository.save(occurrence);
        refreshOccurrenceStock(savedOccurrence);
        invalidateWeekCache(savedOccurrence.getOccurrenceDate(), savedOccurrence.getVenueId());

        OccurrenceCancelResult result = new OccurrenceCancelResult();
        result.setOccurrenceId(savedOccurrence.getId());
        result.setOccurrenceCode(savedOccurrence.getOccurrenceCode());
        result.setPreviousOccurrenceStatus(previousStatus);
        result.setOccurrenceStatus(savedOccurrence.getOccurrenceStatus());
        result.setAffectedBookingCount(affectedBookingCount);
        result.setNotified(Boolean.TRUE.equals(command.getNotifyUsers()));
        result.setTransitionApplied(true);
        result.setCancelReason(savedOccurrence.getCancelReason());
        return result;
    }

    @Transactional
    public OccurrenceRescheduleResult rescheduleOccurrence(Long occurrenceId, RescheduleOccurrenceCommand command) {
        ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        validateOccurrenceReschedulable(occurrence);
        validateOccurrenceTimeRange(command.getNewStartTime(), command.getNewEndTime());

        Venue venue = command.getNewVenueId() == null
                ? requireVenue(occurrence.getVenueId(), false)
                : requireVenue(command.getNewVenueId(), false);
        CandidateSlot candidate = new CandidateSlot(
                occurrence.getTitle(),
                command.getNewStartTime().toLocalDate(),
                command.getNewStartTime(),
                command.getNewEndTime(),
                venue.getId());
        List<ConflictItem> conflicts = findConflicts(candidate, occurrence.getInstructorName(), occurrence.getId());
        if (!conflicts.isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_OCCURRENCE_TIME_CONFLICT, "场次改期冲突，请先处理后再提交");
        }

        LocalDate oldDate = occurrence.getOccurrenceDate();
        Long oldVenueId = occurrence.getVenueId();
        Long previousVenueId = occurrence.getVenueId();
        String previousVenueName = occurrence.getVenueName();
        LocalDateTime previousStartTime = occurrence.getStartTime();
        LocalDateTime previousEndTime = occurrence.getEndTime();

        occurrence.setOccurrenceDate(command.getNewStartTime().toLocalDate());
        occurrence.setStartTime(command.getNewStartTime());
        occurrence.setEndTime(command.getNewEndTime());
        occurrence.setVenueId(venue.getId());
        occurrence.setVenueName(venue.getName());
        occurrence.setBuildingName(venue.getBuildingName());
        occurrence.setRoomNo(venue.getRoomNo());
        occurrence.setBookingOpenTime(shiftTime(previousStartTime, occurrence.getBookingOpenTime(), command.getNewStartTime()));
        occurrence.setBookingCloseTime(shiftTime(previousStartTime, occurrence.getBookingCloseTime(), command.getNewStartTime()));
        occurrence.setCancelDeadlineTime(shiftTime(previousStartTime, occurrence.getCancelDeadlineTime(), command.getNewStartTime()));
        applyOccurrenceStatusByCapacity(occurrence);
        ActivityOccurrence savedOccurrence = activityOccurrenceRepository.save(occurrence);

        List<ActivityBooking> activeBookings = activityBookingRepository.findByOccurrenceIdAndBookingStatusInOrderByBookedAtAsc(
                occurrenceId, ACTIVE_BOOKING_STATUSES);
        int migratedBookingCount = activeBookings.size();
        if (!activeBookings.isEmpty()) {
            for (ActivityBooking booking : activeBookings) {
                booking.setVenueName(savedOccurrence.getVenueName());
                booking.setOccurrenceStartTime(savedOccurrence.getStartTime());
                booking.setOccurrenceEndTime(savedOccurrence.getEndTime());
            }
            activityBookingRepository.saveAll(activeBookings);
        }

        invalidateOccurrenceWeekCaches(oldDate, oldVenueId, savedOccurrence.getOccurrenceDate(), savedOccurrence.getVenueId());
        refreshOccurrenceStock(savedOccurrence);

        OccurrenceRescheduleResult result = new OccurrenceRescheduleResult();
        result.setOldOccurrenceId(savedOccurrence.getId());
        result.setOccurrenceId(savedOccurrence.getId());
        result.setOccurrenceCode(savedOccurrence.getOccurrenceCode());
        result.setPreviousVenueId(previousVenueId);
        result.setPreviousVenueName(previousVenueName);
        result.setPreviousStartTime(previousStartTime);
        result.setPreviousEndTime(previousEndTime);
        result.setMigratedBookingCount(migratedBookingCount);
        result.setNewVenueId(savedOccurrence.getVenueId());
        result.setNewVenueName(savedOccurrence.getVenueName());
        result.setNewStartTime(savedOccurrence.getStartTime());
        result.setNewEndTime(savedOccurrence.getEndTime());
        result.setNotified(Boolean.TRUE.equals(command.getNotifyUsers()));
        result.setTransitionApplied(true);
        result.setReason(trimToNull(command.getReason()));
        return result;
    }

    @Transactional
    public OccurrenceReplaceResult replaceOccurrence(Long occurrenceId, ReplaceOccurrenceCommand command) {
        ActivityOccurrence oldOccurrence = activityOccurrenceRepository.findWithLockById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        validateOccurrenceReplaceable(oldOccurrence);
        String replacementMode = trimToNull(command.getReplacementMode()) == null
                ? null
                : command.getReplacementMode().trim().toUpperCase();
        if (!"CANCEL_OLD_AND_CREATE_NEW".equals(replacementMode)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_REPLACEMENT_MODE_UNSUPPORTED, "当前仅支持 CANCEL_OLD_AND_CREATE_NEW 替换模式");
        }

        ReplaceOccurrencePayload payload = command.getNewOccurrence();
        validateOccurrenceTimeRange(payload.getStartTime(), payload.getEndTime());
        ActivityTemplate template = requireTemplate(payload.getTemplateId());
        Venue venue = requireVenue(payload.getVenueId(), false);
        CandidateSlot candidate = new CandidateSlot(
                trimToNull(payload.getTitle()),
                payload.getStartTime().toLocalDate(),
                payload.getStartTime(),
                payload.getEndTime(),
                venue.getId());
        List<ConflictItem> conflicts = findConflicts(candidate, oldOccurrence.getInstructorName(), oldOccurrence.getId());
        if (!conflicts.isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_OCCURRENCE_TIME_CONFLICT, "替换场次存在时间冲突，请先处理后再提交");
        }

        List<ActivityBooking> activeBookings = activityBookingRepository.findByOccurrenceIdAndBookingStatusInOrderByBookedAtAsc(
                occurrenceId, ACTIVE_BOOKING_STATUSES);
        int bookedSeatCount = activeBookings.stream()
                .filter(item -> "BOOKED".equals(item.getBookingStatus()))
                .mapToInt(item -> defaultIfNull(item.getSeatCount(), 1))
                .sum();
        int waitingSeatCount = activeBookings.stream()
                .filter(item -> "WAITING".equals(item.getBookingStatus()))
                .mapToInt(item -> defaultIfNull(item.getSeatCount(), 1))
                .sum();
        if (bookedSeatCount > payload.getCapacityTotal()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_OCCURRENCE_CAPACITY_INVALID, "新场次容量不能小于已预约人数");
        }
        if (waitingSeatCount > 0 && defaultIfNull(oldOccurrence.getAllowWaiting(), 0) != 1
                && bookedSeatCount + waitingSeatCount > payload.getCapacityTotal()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_OCCURRENCE_CAPACITY_INVALID, "新场次容量不足以承接原候补预约");
        }

        ActivityPlan replacementPlan = buildReplacementPlan(oldOccurrence, template, venue, payload, trimToNull(command.getReason()));
        ActivityPlan savedPlan = activityPlanRepository.save(replacementPlan);
        ActivityOccurrence newOccurrence = buildOccurrence(savedPlan, template, venue, payload.getStartTime(), payload.getEndTime());
        newOccurrence.setSourceType("REPLACED");
        newOccurrence.setReplacementOfOccurrenceId(oldOccurrence.getId());

        int capacityBooked = bookedSeatCount;
        int waitingCount = 0;
        int remainingCapacity = payload.getCapacityTotal() - bookedSeatCount;
        for (ActivityBooking booking : activeBookings) {
            if (!"WAITING".equals(booking.getBookingStatus())) {
                continue;
            }
            int seatCount = defaultIfNull(booking.getSeatCount(), 1);
            if (remainingCapacity >= seatCount) {
                booking.setBookingStatus("BOOKED");
                remainingCapacity -= seatCount;
                capacityBooked += seatCount;
                saveBookingLog(booking, "PROMOTE", "ADMIN", currentOperatorId(), currentOperatorName(), "替换场次后候补转正式");
            } else if (defaultIfNull(newOccurrence.getAllowWaiting(), 0) == 1) {
                waitingCount += seatCount;
            } else {
                throw new BizException(HttpStatus.BAD_REQUEST,
                        ErrorCodes.ACTIVITY_OCCURRENCE_CAPACITY_INVALID, "新场次不支持候补，且容量不足以承接全部候补预约");
            }
        }
        newOccurrence.setCapacityBooked(capacityBooked);
        newOccurrence.setWaitingCount(waitingCount);
        applyOccurrenceStatusByCapacity(newOccurrence);
        ActivityOccurrence savedNewOccurrence = activityOccurrenceRepository.save(newOccurrence);

        Long operatorId = currentOperatorId();
        String operatorName = currentOperatorName();
        for (ActivityBooking booking : activeBookings) {
            booking.setOccurrenceId(savedNewOccurrence.getId());
            booking.setOccurrenceTitle(savedNewOccurrence.getTitle());
            booking.setVenueName(savedNewOccurrence.getVenueName());
            booking.setOccurrenceStartTime(savedNewOccurrence.getStartTime());
            booking.setOccurrenceEndTime(savedNewOccurrence.getEndTime());
            saveBookingLog(booking, "MIGRATE", "ADMIN", operatorId, operatorName, trimToNull(command.getReason()));
        }
        if (!activeBookings.isEmpty()) {
            activityBookingRepository.saveAll(activeBookings);
            qrCodeTicketService.invalidateBookingCodes(activeBookings.stream().map(ActivityBooking::getId).toList(),
                    "OCCURRENCE_REPLACED");
        }

        String oldOccurrenceStatus = oldOccurrence.getOccurrenceStatus();
        LocalDate oldDate = oldOccurrence.getOccurrenceDate();
        Long oldVenueId = oldOccurrence.getVenueId();
        oldOccurrence.setOccurrenceStatus("CANCELLED");
        oldOccurrence.setCancelReason(trimToNull(command.getReason()));
        oldOccurrence.setCapacityBooked(0);
        oldOccurrence.setWaitingCount(0);
        activityOccurrenceRepository.save(oldOccurrence);

        refreshOccurrenceStock(oldOccurrence);
        refreshOccurrenceStock(savedNewOccurrence);
        invalidateOccurrenceWeekCaches(oldDate, oldVenueId, savedNewOccurrence.getOccurrenceDate(), savedNewOccurrence.getVenueId());

        OccurrenceReplaceResult result = new OccurrenceReplaceResult();
        result.setOldOccurrenceId(oldOccurrence.getId());
        result.setOldOccurrenceCode(oldOccurrence.getOccurrenceCode());
        result.setNewOccurrenceId(savedNewOccurrence.getId());
        result.setNewOccurrenceCode(savedNewOccurrence.getOccurrenceCode());
        result.setOldOccurrenceStatus(oldOccurrenceStatus);
        result.setNewOccurrenceStatus(savedNewOccurrence.getOccurrenceStatus());
        result.setMigratedBookingCount(activeBookings.size());
        result.setNotified(Boolean.TRUE.equals(command.getNotifyUsers()));
        result.setTransitionApplied(true);
        result.setReason(trimToNull(command.getReason()));
        return result;
    }

    public PageResponse<BookingSummary> listOccurrenceBookings(Long occurrenceId, BookingQuery query) {
        requireOccurrence(occurrenceId);
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.ASC, "bookedAt", "id"));
        Page<ActivityBooking> bookingPage = activityBookingRepository.findAll(buildOccurrenceBookingSpecification(occurrenceId, query), pageable);
        return PageResponse.from(bookingPage.map(this::toBookingSummary));
    }

    public UserWeekResponse userWeeklyOccurrences(Long userId, LocalDate weekStart, Long venueId, boolean onlyBookable, String keyword) {
        LocalDate normalizedWeekStart = normalizeWeekStart(weekStart);
        LocalDate weekEnd = normalizedWeekStart.plusDays(6);
        List<ActivityOccurrence> occurrences = loadWeekOccurrences(normalizedWeekStart, weekEnd, venueId).stream()
                .filter(item -> USER_VISIBLE_OCCURRENCE_STATUSES.contains(item.getOccurrenceStatus()))
                .filter(item -> isBlank(keyword)
                        || contains(item.getTitle(), keyword)
                        || contains(item.getVenueName(), keyword)
                        || contains(item.getInstructorName(), keyword))
                .sorted(Comparator.comparing(ActivityOccurrence::getStartTime))
                .toList();

        Set<Long> alreadyBooked = activityBookingRepository.findByUserIdAndBookingStatusInOrderByBookedAtDesc(userId, EXISTING_BOOKING_STATUSES)
                .stream()
                .map(ActivityBooking::getOccurrenceId)
                .collect(Collectors.toSet());

        UserWeekResponse response = new UserWeekResponse();
        response.setWeekStart(normalizedWeekStart);
        response.setWeekEnd(weekEnd);
        for (int i = 0; i < 7; i++) {
            LocalDate date = normalizedWeekStart.plusDays(i);
            UserDayScheduleRow day = new UserDayScheduleRow();
            day.setDate(date);
            response.getDays().add(day);
        }
        Map<LocalDate, UserDayScheduleRow> dayMap = response.getDays().stream()
                .collect(Collectors.toMap(UserDayScheduleRow::getDate, item -> item, (left, right) -> left, LinkedHashMap::new));
        for (ActivityOccurrence occurrence : occurrences) {
            UserOccurrenceItem item = toUserOccurrenceItem(occurrence, alreadyBooked.contains(occurrence.getId()));
            if (onlyBookable && !item.isBookable()) {
                continue;
            }
            UserDayScheduleRow day = dayMap.get(occurrence.getOccurrenceDate());
            if (day != null) {
                day.getItems().add(item);
            }
        }
        return response;
    }

    public PageResponse<UserOccurrenceItem> listUserOccurrences(Long userId, UserOccurrenceQuery query) {
        if (query.getStartDate() != null && query.getEndDate() != null && query.getEndDate().isBefore(query.getStartDate())) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.ACTIVITY_OCCURRENCE_DATE_RANGE_INVALID, "结束日期不能早于开始日期");
        }
        Set<Long> alreadyBookedOccurrenceIds = activityBookingRepository
                .findByUserIdAndBookingStatusInOrderByBookedAtDesc(userId, EXISTING_BOOKING_STATUSES)
                .stream()
                .map(ActivityBooking::getOccurrenceId)
                .collect(Collectors.toSet());
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.ASC, "startTime", "id"));
        Page<ActivityOccurrence> occurrencePage = activityOccurrenceRepository.findAll(
                buildUserOccurrenceSpecification(query, alreadyBookedOccurrenceIds), pageable);
        return PageResponse.from(occurrencePage.map(item -> toUserOccurrenceItem(item, alreadyBookedOccurrenceIds.contains(item.getId()))));
    }

    public PageResponse<UserOccurrenceItem> listPublicOccurrences(UserOccurrenceQuery query) {
        if (query.getStartDate() != null && query.getEndDate() != null && query.getEndDate().isBefore(query.getStartDate())) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.ACTIVITY_OCCURRENCE_DATE_RANGE_INVALID, "结束日期不能早于开始日期");
        }
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.ASC, "startTime", "id"));
        Page<ActivityOccurrence> occurrencePage = activityOccurrenceRepository.findAll(
                buildPublicOccurrenceSpecification(query), pageable);
        return PageResponse.from(occurrencePage.map(item -> toUserOccurrenceItem(item, false)));
    }

    public PageResponse<CoursePlanSummary> listUserCoursePlans(Long userId, CoursePlanQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.ASC, "startDate", "id"));
        Page<ActivityPlan> planPage = activityPlanRepository.findAll(buildUserCoursePlanSpecification(query), pageable);
        return PageResponse.from(planPage.map(plan -> toCoursePlanSummary(plan, userId)));
    }

    public CoursePlanDetail getUserCoursePlanDetail(Long userId, Long planId) {
        ActivityPlan plan = requireCoursePlan(planId);
        CoursePlanDetail detail = new CoursePlanDetail();
        copyCourseSummary(toCoursePlanSummary(plan, userId), detail);
        List<ActivityOccurrence> occurrences = activityOccurrenceRepository.findByPlanIdOrderByStartTimeAsc(planId).stream()
                .filter(item -> USER_VISIBLE_OCCURRENCE_STATUSES.contains(item.getOccurrenceStatus()))
                .toList();
        Set<Long> bookedOccurrenceIds = activityBookingRepository
                .findByUserIdAndOccurrenceIdInAndBookingStatusIn(userId,
                        occurrences.isEmpty() ? List.of(-1L) : occurrences.stream().map(ActivityOccurrence::getId).toList(),
                        EXISTING_BOOKING_STATUSES)
                .stream()
                .map(ActivityBooking::getOccurrenceId)
                .collect(Collectors.toSet());
        detail.setOccurrences(occurrences.stream()
                .map(item -> toUserOccurrenceItem(item, bookedOccurrenceIds.contains(item.getId())))
                .toList());
        detail.setNotice(plan.getNotice());
        return detail;
    }

    public CourseEnrollmentResult createCourseEnrollment(UserAccount user, CourseEnrollmentCommand command) {
        validateBookingClientRequestId(command.getClientRequestId());
        ActivityPlan plan = requireCoursePlan(command.getPlanId());
        String userLockKey = "activity:course:userlock:" + user.getId();
        if (!acquireLock(userLockKey, Duration.ofSeconds(5))) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_PROCESSING, "请求处理中，请勿重复提交");
        }
        try {
            return transactionTemplate.execute(status -> createCourseEnrollmentInTransaction(user, plan, command));
        } finally {
            releaseLock(userLockKey);
        }
    }

    public PageResponse<CourseEnrollmentSummary> listUserCourseEnrollments(Long userId, CourseEnrollmentQuery query) {
        List<ActivityBooking> bookings = activityBookingRepository.findByUserIdAndBookingStatusInOrderByBookedAtDesc(userId, EXISTING_BOOKING_STATUSES);
        Map<Long, List<ActivityBooking>> byPlan = bookings.stream()
                .filter(item -> item.getPlanId() != null)
                .collect(Collectors.groupingBy(ActivityBooking::getPlanId, LinkedHashMap::new, Collectors.toList()));
        List<CourseEnrollmentSummary> records = byPlan.entrySet().stream()
                .map(entry -> toCourseEnrollmentSummary(entry.getKey(), entry.getValue()))
                .filter(Objects::nonNull)
                .filter(item -> query.getKeyword() == null || query.getKeyword().isBlank() || contains(item.getTitle(), query.getKeyword()))
                .sorted(Comparator.comparing(CourseEnrollmentSummary::getEnrolledAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return paginateList(records, Math.max(query.getPage(), 1), Math.max(query.getSize(), 1));
    }

    public ActivityOccurrenceDetail userOccurrenceDetail(Long userId, Long occurrenceId) {
        ActivityOccurrence occurrence = requireOccurrence(occurrenceId);
        return buildOccurrenceDetail(occurrence, userId);
    }

    public BookingResult createBooking(UserAccount user, CreateBookingCommand command) {
        validateBookingClientRequestId(command.getClientRequestId());
        String userLockKey = "activity:booking:userlock:" + user.getId();
        if (!acquireLock(userLockKey, Duration.ofSeconds(5))) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_PROCESSING, "请求处理中，请勿重复提交");
        }
        try {
            return activityBookingRequestService.execute(
                    user.getId(),
                    "CREATE",
                    command.getClientRequestId(),
                    command.getOccurrenceId(),
                    command,
                    BookingResult.class,
                    () -> createBookingInternal(user, command)
            );
        } finally {
            releaseLock(userLockKey);
        }
    }

    public BookingSummary cancelBooking(UserAccount user, Long bookingId, CancelBookingCommand command) {
        validateBookingClientRequestId(command.getClientRequestId());
        ActivityBooking booking = activityBookingRepository.findByIdAndUserId(bookingId, user.getId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
        String userLockKey = "activity:booking:userlock:" + user.getId();
        if (!acquireLock(userLockKey, Duration.ofSeconds(5))) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_PROCESSING, "请求处理中，请勿重复提交");
        }
        try {
            return activityBookingRequestService.execute(
                    user.getId(),
                    "CANCEL",
                    command.getClientRequestId(),
                    booking.getOccurrenceId(),
                    Map.of("bookingId", bookingId, "reason", command.getReason()),
                    BookingSummary.class,
                    () -> cancelBookingInternal(user, bookingId, command)
            );
        } finally {
            releaseLock(userLockKey);
        }
    }

    public PageResponse<BookingSummary> listUserBookings(Long userId, BookingQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.getPage(), 1) - 1,
                Math.max(query.getSize(), 1),
                Sort.by(Sort.Direction.DESC, "bookedAt", "id"));
        Page<ActivityBooking> bookingPage = activityBookingRepository.findAll(buildUserBookingSpecification(userId, query), pageable);
        return PageResponse.from(bookingPage.map(this::toBookingSummary));
    }

    public BookingDetail getUserBookingDetail(Long userId, Long bookingId) {
        ActivityBooking booking = activityBookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
        ActivityOccurrence occurrence = requireOccurrence(booking.getOccurrenceId());
        return toBookingDetail(booking, occurrence);
    }

    private void applyTemplate(ActivityTemplate entity, TemplateCommand command, Long currentId) {
        String templateCode = trimToNull(command.getTemplateCode());
        if (templateCode == null) {
            throw new BizException("模板编码不能为空");
        }
        if (trimToNull(command.getName()) == null) {
            throw new BizException(ErrorCodes.ACTIVITY_PLAN_TEMPLATE_NAME_REQUIRED, "模板名称不能为空");
        }
        activityTemplateRepository.findByTemplateCode(templateCode)
                .filter(item -> currentId == null || !item.getId().equals(currentId))
                .ifPresent(item -> {
                    throw new BizException(HttpStatus.CONFLICT,
                            ErrorCodes.ACTIVITY_PLAN_TEMPLATE_CODE_DUPLICATED, "活动模板编码已存在");
                });

        entity.setTemplateCode(templateCode.toUpperCase());
        entity.setName(command.getName().trim());
        entity.setCategory(trimToNull(command.getCategory()));
        entity.setTags(trimToNull(command.getTags()));
        entity.setDescription(trimToNull(command.getDescription()));
        entity.setNotice(trimToNull(command.getNotice()));
        ActivityBookingRule bookingRule = command.getBookingRuleId() == null
                ? null
                : activityBookingRuleService.requireEnabledRule(command.getBookingRuleId(), "活动模板");
        entity.setBookingRuleId(bookingRule == null ? null : bookingRule.getId());
        entity.setBookingRuleName(bookingRule == null ? null : bookingRule.getRuleName());
        entity.setDefaultCapacity(defaultIfNull(command.getDefaultCapacity(), 30));
        entity.setDefaultDurationMinutes(defaultIfNull(command.getDefaultDurationMinutes(), 120));
        entity.setAllowWaiting(defaultIfNull(command.getAllowWaiting(), 0));
        entity.setAllowUserTimeConflict(defaultIfNull(command.getAllowUserTimeConflict(), 0));
        entity.setBookingOpenMinutesBefore(defaultIfNull(command.getBookingOpenMinutesBefore(), 10080));
        entity.setBookingCloseMinutesBefore(defaultIfNull(command.getBookingCloseMinutesBefore(), 30));
        entity.setCancelDeadlineMinutesBefore(defaultIfNull(command.getCancelDeadlineMinutesBefore(), 60));
        entity.setStatus(defaultIfNull(command.getStatus(), 1));
        if (entity.getDefaultCapacity() <= 0) {
            throw new BizException("默认容量必须大于0");
        }
        if (entity.getDefaultDurationMinutes() <= 0) {
            throw new BizException("默认时长必须大于0");
        }
    }

    private ActivityPlan buildPlanForOneOff(OneOffPlanCommand command,
                                            ActivityTemplate template,
                                            Venue venue,
                                            ActivityBookingRule bookingRule) {
        if (command.getStartTime() == null || command.getEndTime() == null || !command.getEndTime().isAfter(command.getStartTime())) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_DATE_RANGE_INVALID, "开始时间和结束时间不合法");
        }
        ActivityPlan plan = new ActivityPlan();
        plan.setPlanCode(generatePlanCode());
        plan.setPlanType("ONE_OFF");
        plan.setTemplateId(template.getId());
        plan.setTemplateCode(template.getTemplateCode());
        plan.setTemplateName(template.getName());
        plan.setTitle(resolveTitle(command.getTitle(), template.getName()));
        plan.setCategory(template.getCategory());
        fillVenueInfo(plan, venue);
        plan.setInstructorName(trimToNull(command.getInstructorName()));
        plan.setOrganizerName(trimToNull(command.getOrganizerName()));
        plan.setStartDate(command.getStartTime().toLocalDate());
        plan.setEndDate(command.getEndTime().toLocalDate());
        plan.setStartClock(command.getStartTime().toLocalTime().truncatedTo(ChronoUnit.SECONDS).toString());
        plan.setEndClock(command.getEndTime().toLocalTime().truncatedTo(ChronoUnit.SECONDS).toString());
        applyBookingRuleSnapshot(plan, template, bookingRule, command.getAllowWaiting(),
                command.getBookingOpenMinutesBefore(), command.getBookingCloseMinutesBefore(),
                command.getCancelDeadlineMinutesBefore());
        plan.setCapacityTotal(resolveCapacity(command.getCapacityTotal(), template.getDefaultCapacity(), venue.getCapacity()));
        plan.setPublishStatus(resolveCreatePublishStatus(command.getPublishStatus()));
        plan.setPlanStatus("ACTIVE");
        plan.setLegacyStatus("ACTIVE");
        plan.setNotice(trimToNull(command.getNotice()) == null ? template.getNotice() : trimToNull(command.getNotice()));
        plan.setRemark(trimToNull(command.getRemark()));
        return plan;
    }

    private ActivityPlan buildPlanForRecurring(RecurringPlanCommand command,
                                               ActivityTemplate template,
                                               Venue venue,
        ActivityBookingRule bookingRule) {
        LocalTime startClock = parseClock(command.getStartClock(), "开始时间");
        LocalTime endClock = parseClock(command.getEndClock(), "结束时间");
        if (!endClock.isAfter(startClock)) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_DATE_RANGE_INVALID, "结束时间必须晚于开始时间");
        }
        if (command.getStartDate() == null || command.getEndDate() == null || command.getEndDate().isBefore(command.getStartDate())) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_DATE_RANGE_INVALID, "课程日期范围不合法");
        }
        if (normalizeDays(command.getDaysOfWeek()).isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_DAY_OF_WEEK_INVALID, "请至少选择一个上课星期");
        }

        ActivityPlan plan = new ActivityPlan();
        plan.setPlanCode(generatePlanCode());
        plan.setPlanType("RECURRING");
        plan.setTemplateId(template.getId());
        plan.setTemplateCode(template.getTemplateCode());
        plan.setTemplateName(template.getName());
        plan.setTitle(resolveTitle(command.getTitle(), template.getName()));
        plan.setCategory(template.getCategory());
        fillVenueInfo(plan, venue);
        plan.setInstructorName(trimToNull(command.getInstructorName()));
        plan.setOrganizerName(trimToNull(command.getOrganizerName()));
        plan.setStartDate(command.getStartDate());
        plan.setEndDate(command.getEndDate());
        plan.setStartClock(startClock.truncatedTo(ChronoUnit.SECONDS).toString());
        plan.setEndClock(endClock.truncatedTo(ChronoUnit.SECONDS).toString());
        applyBookingRuleSnapshot(plan, template, bookingRule, command.getAllowWaiting(),
                command.getBookingOpenMinutesBefore(), command.getBookingCloseMinutesBefore(),
                command.getCancelDeadlineMinutesBefore());
        plan.setCapacityTotal(resolveCapacity(command.getCapacityTotal(), template.getDefaultCapacity(), venue.getCapacity()));
        plan.setPublishStatus(resolveCreatePublishStatus(command.getPublishStatus()));
        plan.setPlanStatus("ACTIVE");
        plan.setLegacyStatus("ACTIVE");
        plan.setNotice(trimToNull(command.getNotice()) == null ? template.getNotice() : trimToNull(command.getNotice()));
        plan.setRemark(trimToNull(command.getRemark()));
        return plan;
    }

    private ActivityOccurrence buildOccurrence(ActivityPlan plan, ActivityTemplate template, Venue venue, LocalDateTime startTime, LocalDateTime endTime) {
        ActivityOccurrence occurrence = new ActivityOccurrence();
        occurrence.setOccurrenceCode(generateOccurrenceCode());
        occurrence.setPlanId(plan.getId());
        occurrence.setTemplateId(plan.getTemplateId());
        occurrence.setTemplateCode(plan.getTemplateCode());
        occurrence.setTemplateName(plan.getTemplateName());
        occurrence.setCategory(plan.getCategory());
        occurrence.setTitle(plan.getTitle());
        occurrence.setOccurrenceDate(startTime.toLocalDate());
        occurrence.setStartTime(startTime);
        occurrence.setEndTime(endTime);
        occurrence.setVenueId(venue.getId());
        occurrence.setVenueName(venue.getName());
        occurrence.setBuildingName(venue.getBuildingName());
        occurrence.setRoomNo(venue.getRoomNo());
        occurrence.setInstructorName(plan.getInstructorName());
        occurrence.setOrganizerName(plan.getOrganizerName());
        occurrence.setBookingRuleId(plan.getBookingRuleId());
        occurrence.setBookingRuleName(plan.getBookingRuleName());
        occurrence.setTimetableTemplateId(plan.getTimetableTemplateId());
        occurrence.setTimetableTemplateCode(plan.getTimetableTemplateCode());
        occurrence.setTimetableTemplateName(plan.getTimetableTemplateName());
        occurrence.setTimetableSlotId(plan.getTimetableSlotId());
        occurrence.setTimetableSlotPeriod(plan.getTimetableSlotPeriod());
        occurrence.setTimetableSlotName(plan.getTimetableSlotName());
        occurrence.setCapacityTotal(plan.getCapacityTotal());
        occurrence.setCapacityBooked(0);
        occurrence.setWaitingCount(0);
        occurrence.setAllowWaiting(plan.getAllowWaiting());
        occurrence.setAllowCancel(plan.getAllowCancel());
        occurrence.setRealNameRequired(plan.getRealNameRequired());
        occurrence.setApprovalMode(plan.getApprovalMode());
        occurrence.setAllowUserOverlapBooking(plan.getAllowUserOverlapBooking());
        occurrence.setAllowGroupBooking(plan.getAllowGroupBooking());
        occurrence.setMaxGroupSize(plan.getMaxGroupSize());
        occurrence.setBookingOpenTime(startTime.minusMinutes(plan.getBookingOpenMinutesBefore()));
        occurrence.setBookingCloseTime(startTime.minusMinutes(plan.getBookingCloseMinutesBefore()));
        occurrence.setCancelDeadlineTime(startTime.minusMinutes(plan.getCancelDeadlineMinutesBefore()));
        occurrence.setOccurrenceStatus(resolveInitialOccurrenceStatus(plan, occurrence));
        occurrence.setPlanType(plan.getPlanType());
        occurrence.setNotice(plan.getNotice() == null ? template.getNotice() : plan.getNotice());
        occurrence.setSourceType("PLAN");
        return occurrence;
    }

    private ActivityTimetableSlot applyTimetableSlot(RecurringPlanCommand command) {
        ActivityTimetableSlot slot = activityTimetableTemplateService.requireEnabledSlot(
                command.getTimetableTemplateId(), command.getTimetableSlotId());
        if (slot == null) {
            return null;
        }
        command.setTimetableTemplateId(slot.getTemplateId());
        command.setStartClock(slot.getStartClock().truncatedTo(ChronoUnit.SECONDS).toString());
        command.setEndClock(slot.getEndClock().truncatedTo(ChronoUnit.SECONDS).toString());
        return slot;
    }

    private ActivityTimetableSlot applyTimetableSlot(ConflictCheckCommand command) {
        ActivityTimetableSlot slot = activityTimetableTemplateService.requireEnabledSlot(
                command.getTimetableTemplateId(), command.getTimetableSlotId());
        if (slot == null) {
            return null;
        }
        command.setTimetableTemplateId(slot.getTemplateId());
        command.setStartClock(slot.getStartClock().truncatedTo(ChronoUnit.SECONDS).toString());
        command.setEndClock(slot.getEndClock().truncatedTo(ChronoUnit.SECONDS).toString());
        return slot;
    }

    private void applyTimetableSnapshot(ActivityPlan plan, ActivityTimetableSlot slot) {
        if (slot == null) {
            return;
        }
        ActivityTimetableTemplate template = activityTimetableTemplateService.requireTemplate(slot.getTemplateId());
        plan.setTimetableTemplateId(template.getId());
        plan.setTimetableTemplateCode(template.getTemplateCode());
        plan.setTimetableTemplateName(template.getTemplateName());
        plan.setTimetableSlotId(slot.getId());
        plan.setTimetableSlotPeriod(slot.getPeriodName());
        plan.setTimetableSlotName(slot.getSlotName());
    }

    private List<CandidateSlot> buildCandidateSlots(ConflictCheckCommand command) {
        Long venueId = command.getVenueId();
        if (venueId == null) {
            throw new BizException("请选择活动场地");
        }
        String mode = trimToNull(command.getMode());
        if ("RECURRING".equalsIgnoreCase(mode)) {
            LocalTime startClock = parseClock(command.getStartClock(), "开始时间");
            LocalTime endClock = parseClock(command.getEndClock(), "结束时间");
            if (command.getStartDate() == null || command.getEndDate() == null) {
                throw new BizException("请填写课程起止日期");
            }
            if (!command.getEndDate().isAfter(command.getStartDate()) && !command.getEndDate().isEqual(command.getStartDate())) {
                throw new BizException("结束日期不能早于开始日期");
            }
            return buildRecurringSlots(resolveTitle(command.getTitle(), requireTemplate(command.getTemplateId()).getName()), venueId,
                    command.getStartDate(), command.getEndDate(), startClock, endClock, normalizeDays(command.getDaysOfWeek()));
        }
        if (command.getStartTime() == null || command.getEndTime() == null) {
            throw new BizException("请填写开始时间和结束时间");
        }
        if (!command.getEndTime().isAfter(command.getStartTime())) {
            throw new BizException("结束时间必须晚于开始时间");
        }
        return List.of(new CandidateSlot(resolveTitle(command.getTitle(), requireTemplate(command.getTemplateId()).getName()),
                command.getStartTime().toLocalDate(), command.getStartTime(), command.getEndTime(), venueId));
    }

    private List<CandidateSlot> buildRecurringSlots(String title,
                                                    Long venueId,
                                                    LocalDate startDate,
                                                    LocalDate endDate,
                                                    LocalTime startClock,
                                                    LocalTime endClock,
                                                    Set<Integer> daysOfWeek) {
        List<CandidateSlot> result = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            if (daysOfWeek.contains(cursor.getDayOfWeek().getValue())) {
                result.add(new CandidateSlot(title, cursor, LocalDateTime.of(cursor, startClock), LocalDateTime.of(cursor, endClock), venueId));
            }
            cursor = cursor.plusDays(1);
        }
        return result;
    }

    private List<ConflictItem> findConflicts(CandidateSlot candidate, String instructorName, Long excludeOccurrenceId) {
        List<ConflictItem> conflicts = new ArrayList<>();
        for (VenueBlock block : venueBlockRepository.findByVenueIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThan(
                candidate.getVenueId(), 1, candidate.getEndTime(), candidate.getStartTime())) {
            conflicts.add(buildVenueBlockConflictItem(candidate, block));
        }
        for (ActivityOccurrence item : activityOccurrenceRepository.findByVenueIdAndOccurrenceStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                candidate.getVenueId(), CONFLICT_OCCURRENCE_STATUSES, candidate.getEndTime(), candidate.getStartTime())) {
            if (excludeOccurrenceId != null && Objects.equals(excludeOccurrenceId, item.getId())) {
                continue;
            }
            conflicts.add(buildConflictItem("VENUE", candidate, item));
        }
        String normalizedInstructor = trimToNull(instructorName);
        if (normalizedInstructor != null) {
            for (ActivityOccurrence item : activityOccurrenceRepository.findByInstructorNameAndOccurrenceStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                    normalizedInstructor, CONFLICT_OCCURRENCE_STATUSES, candidate.getEndTime(), candidate.getStartTime())) {
                if (excludeOccurrenceId != null && Objects.equals(excludeOccurrenceId, item.getId())) {
                    continue;
                }
                conflicts.add(buildConflictItem("INSTRUCTOR", candidate, item));
            }
        }
        return conflicts;
    }

    private ActivityOccurrenceDetail buildOccurrenceDetail(ActivityOccurrence occurrence, Long userId) {
        ActivityOccurrenceDetail detail = new ActivityOccurrenceDetail();
        detail.setOccurrenceId(occurrence.getId());
        detail.setOccurrenceCode(occurrence.getOccurrenceCode());
        detail.setPlanId(occurrence.getPlanId());
        detail.setTemplateId(occurrence.getTemplateId());
        detail.setTemplateName(occurrence.getTemplateName());
        detail.setCategory(occurrence.getCategory());
        detail.setPlanType(occurrence.getPlanType());
        detail.setSourceType(occurrence.getSourceType());
        detail.setTimetableTemplateId(occurrence.getTimetableTemplateId());
        detail.setTimetableTemplateName(occurrence.getTimetableTemplateName());
        detail.setTimetableSlotId(occurrence.getTimetableSlotId());
        detail.setTimetableSlotName(occurrence.getTimetableSlotName());
        detail.setBookingRuleId(occurrence.getBookingRuleId());
        detail.setBookingRuleName(occurrence.getBookingRuleName());
        detail.setTitle(occurrence.getTitle());
        detail.setVenueId(occurrence.getVenueId());
        detail.setVenueName(occurrence.getVenueName());
        detail.setBuildingName(occurrence.getBuildingName());
        detail.setRoomNo(occurrence.getRoomNo());
        detail.setInstructorName(occurrence.getInstructorName());
        detail.setOrganizerName(occurrence.getOrganizerName());
        detail.setStartTime(occurrence.getStartTime());
        detail.setEndTime(occurrence.getEndTime());
        detail.setCapacityTotal(occurrence.getCapacityTotal());
        detail.setCapacityBooked(occurrence.getCapacityBooked());
        detail.setRemainingCapacity(Math.max(occurrence.getCapacityTotal() - occurrence.getCapacityBooked(), 0));
        detail.setWaitingCount(occurrence.getWaitingCount());
        detail.setAllowWaiting(occurrence.getAllowWaiting());
        detail.setAllowCancel(occurrence.getAllowCancel());
        detail.setApprovalMode(occurrence.getApprovalMode());
        detail.setAllowUserOverlapBooking(occurrence.getAllowUserOverlapBooking());
        detail.setAllowGroupBooking(occurrence.getAllowGroupBooking());
        detail.setMaxGroupSize(occurrence.getMaxGroupSize());
        detail.setStatus(occurrence.getOccurrenceStatus());
        detail.setBookable(isOccurrenceBookable(occurrence));
        detail.setAlreadyBooked(userId != null && activityBookingRepository.existsByOccurrenceIdAndUserIdAndBookingStatusIn(
                occurrence.getId(), userId, EXISTING_BOOKING_STATUSES));
        detail.setBookingOpenTime(occurrence.getBookingOpenTime());
        detail.setBookingCloseTime(occurrence.getBookingCloseTime());
        detail.setCancelDeadlineTime(occurrence.getCancelDeadlineTime());
        detail.setNotice(occurrence.getNotice());
        return detail;
    }

    private UserOccurrenceItem toUserOccurrenceItem(ActivityOccurrence occurrence, boolean alreadyBooked) {
        UserOccurrenceItem item = new UserOccurrenceItem();
        item.setOccurrenceId(occurrence.getId());
        item.setTemplateId(occurrence.getTemplateId());
        item.setTemplateName(occurrence.getTemplateName());
        item.setCategory(occurrence.getCategory());
        item.setTitle(occurrence.getTitle());
        item.setStartTime(occurrence.getStartTime());
        item.setEndTime(occurrence.getEndTime());
        item.setVenueId(occurrence.getVenueId());
        item.setVenueName(occurrence.getVenueName());
        item.setBuildingName(occurrence.getBuildingName());
        item.setRoomNo(occurrence.getRoomNo());
        item.setInstructorName(occurrence.getInstructorName());
        item.setCapacityTotal(occurrence.getCapacityTotal());
        item.setCapacityBooked(occurrence.getCapacityBooked());
        item.setRemainingCapacity(Math.max(occurrence.getCapacityTotal() - occurrence.getCapacityBooked(), 0));
        item.setStatus(occurrence.getOccurrenceStatus());
        item.setAllowWaiting(occurrence.getAllowWaiting());
        item.setBookable(isOccurrenceBookable(occurrence) && !alreadyBooked);
        item.setAlreadyBooked(alreadyBooked);
        return item;
    }

    private TimetableItem toTimetableItem(ActivityOccurrence occurrence) {
        TimetableItem item = new TimetableItem();
        item.setItemType("OCCURRENCE");
        item.setOccurrenceId(occurrence.getId());
        item.setPlanType(occurrence.getPlanType());
        item.setSourceType(occurrence.getSourceType());
        item.setTitle(occurrence.getTitle());
        item.setStartTime(occurrence.getStartTime());
        item.setEndTime(occurrence.getEndTime());
        item.setStatus(occurrence.getOccurrenceStatus());
        item.setCapacityTotal(occurrence.getCapacityTotal());
        item.setCapacityBooked(occurrence.getCapacityBooked());
        item.setWaitingCount(occurrence.getWaitingCount());
        item.setTimetableTemplateId(occurrence.getTimetableTemplateId());
        item.setTimetableTemplateName(occurrence.getTimetableTemplateName());
        item.setTimetableSlotId(occurrence.getTimetableSlotId());
        item.setTimetableSlotName(occurrence.getTimetableSlotName());
        return item;
    }

    private ActivityOccurrenceSummary toOccurrenceSummary(ActivityOccurrence occurrence) {
        ActivityOccurrenceSummary summary = new ActivityOccurrenceSummary();
        summary.setOccurrenceId(occurrence.getId());
        summary.setOccurrenceCode(occurrence.getOccurrenceCode());
        summary.setPlanId(occurrence.getPlanId());
        summary.setTemplateId(occurrence.getTemplateId());
        summary.setTemplateName(occurrence.getTemplateName());
        summary.setCategory(occurrence.getCategory());
        summary.setPlanType(occurrence.getPlanType());
        summary.setSourceType(occurrence.getSourceType());
        summary.setTimetableTemplateId(occurrence.getTimetableTemplateId());
        summary.setTimetableTemplateName(occurrence.getTimetableTemplateName());
        summary.setTimetableSlotId(occurrence.getTimetableSlotId());
        summary.setTimetableSlotName(occurrence.getTimetableSlotName());
        summary.setTitle(occurrence.getTitle());
        summary.setVenueId(occurrence.getVenueId());
        summary.setVenueName(occurrence.getVenueName());
        summary.setBuildingName(occurrence.getBuildingName());
        summary.setRoomNo(occurrence.getRoomNo());
        summary.setInstructorName(occurrence.getInstructorName());
        summary.setStartTime(occurrence.getStartTime());
        summary.setEndTime(occurrence.getEndTime());
        summary.setCapacityTotal(occurrence.getCapacityTotal());
        summary.setCapacityBooked(occurrence.getCapacityBooked());
        summary.setRemainingCapacity(Math.max(occurrence.getCapacityTotal() - occurrence.getCapacityBooked(), 0));
        summary.setStatus(occurrence.getOccurrenceStatus());
        return summary;
    }

    private BookingSummary toBookingSummary(ActivityBooking booking) {
        BookingSummary summary = new BookingSummary();
        summary.setBookingId(booking.getId());
        summary.setBookingNo(booking.getBookingNo());
        summary.setOccurrenceId(booking.getOccurrenceId());
        summary.setOccurrenceTitle(booking.getOccurrenceTitle());
        summary.setVenueName(booking.getVenueName());
        summary.setUserId(booking.getUserId());
        summary.setUserName(booking.getUserName());
        summary.setUserMobile(booking.getUserMobile());
        summary.setSeatCount(booking.getSeatCount());
        summary.setBookingStatus(booking.getBookingStatus());
        summary.setOccurrenceStartTime(booking.getOccurrenceStartTime());
        summary.setOccurrenceEndTime(booking.getOccurrenceEndTime());
        summary.setBookedAt(booking.getBookedAt());
        summary.setCancelledAt(booking.getCancelledAt());
        summary.setCancelReason(booking.getCancelReason());
        summary.setCheckInAt(booking.getCheckInAt());
        summary.setCheckInMethod(booking.getCheckInMethod());
        applyReminderStatus(summary, booking.getId());
        return summary;
    }

    private BookingResult toBookingResult(ActivityBooking booking, ActivityOccurrence occurrence) {
        BookingResult result = new BookingResult();
        result.setBookingId(booking.getId());
        result.setBookingNo(booking.getBookingNo());
        result.setBookingStatus(booking.getBookingStatus());
        result.setOccurrenceId(booking.getOccurrenceId());
        result.setRemainingCapacity(Math.max(occurrence.getCapacityTotal() - occurrence.getCapacityBooked(), 0));
        return result;
    }

    private BookingDetail toBookingDetail(ActivityBooking booking, ActivityOccurrence occurrence) {
        BookingDetail detail = new BookingDetail();
        detail.setBookingId(booking.getId());
        detail.setBookingNo(booking.getBookingNo());
        detail.setOccurrenceId(booking.getOccurrenceId());
        detail.setOccurrenceTitle(booking.getOccurrenceTitle());
        detail.setVenueId(booking.getVenueId());
        detail.setVenueName(booking.getVenueName());
        detail.setBuildingName(occurrence.getBuildingName());
        detail.setRoomNo(occurrence.getRoomNo());
        detail.setUserId(booking.getUserId());
        detail.setUserName(booking.getUserName());
        detail.setUserMobile(booking.getUserMobile());
        detail.setSeatCount(booking.getSeatCount());
        detail.setBookingStatus(booking.getBookingStatus());
        detail.setOccurrenceStatus(occurrence.getOccurrenceStatus());
        detail.setOccurrenceStartTime(booking.getOccurrenceStartTime());
        detail.setOccurrenceEndTime(booking.getOccurrenceEndTime());
        detail.setBookingOpenTime(occurrence.getBookingOpenTime());
        detail.setBookingCloseTime(occurrence.getBookingCloseTime());
        detail.setCancelDeadlineTime(occurrence.getCancelDeadlineTime());
        detail.setAllowCancel(occurrence.getAllowCancel());
        detail.setCanCancel(canCancelBooking(booking, occurrence));
        detail.setBookingCodeAvailable(qrCodeTicketService.isBookingCodeAvailable(booking, occurrence));
        detail.setBookedAt(booking.getBookedAt());
        detail.setCancelledAt(booking.getCancelledAt());
        detail.setCancelReason(booking.getCancelReason());
        detail.setCheckInAt(booking.getCheckInAt());
        detail.setCheckInMethod(booking.getCheckInMethod());
        detail.setNotice(occurrence.getNotice());
        applyReminderStatus(detail, booking.getId());
        return detail;
    }

    private CourseEnrollmentResult createCourseEnrollmentInTransaction(UserAccount user,
                                                                       ActivityPlan plan,
                                                                       CourseEnrollmentCommand command) {
        List<ActivityOccurrence> bookableOccurrences = activityOccurrenceRepository.findByPlanIdOrderByStartTimeAsc(plan.getId()).stream()
                .filter(item -> USER_VISIBLE_OCCURRENCE_STATUSES.contains(item.getOccurrenceStatus()))
                .filter(item -> item.getEndTime() == null || !item.getEndTime().isBefore(LocalDateTime.now()))
                .toList();
        if (bookableOccurrences.isEmpty()) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "课程暂无可报名课次");
        }
        List<Long> occurrenceIds = bookableOccurrences.stream().map(ActivityOccurrence::getId).toList();
        List<ActivityBooking> existing = activityBookingRepository
                .findByUserIdAndOccurrenceIdInAndBookingStatusIn(user.getId(), occurrenceIds, EXISTING_BOOKING_STATUSES);
        if (!existing.isEmpty()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_ALREADY_EXISTS, "您已报名过该课程");
        }
        List<BookingResult> bookings = new ArrayList<>();
        for (ActivityOccurrence occurrence : bookableOccurrences) {
            CreateBookingCommand subCommand = new CreateBookingCommand();
            subCommand.setOccurrenceId(occurrence.getId());
            subCommand.setSeatCount(1);
            subCommand.setClientRequestId(command.getClientRequestId() + "-" + occurrence.getId());
            bookings.add(createBookingInTransaction(user, subCommand, 1, true));
        }
        CourseEnrollmentResult result = new CourseEnrollmentResult();
        result.setPlanId(plan.getId());
        result.setTitle(plan.getTitle());
        result.setBookingStatus("BOOKED");
        result.setBookedOccurrenceCount(bookings.size());
        result.setBookingIds(bookings.stream().map(BookingResult::getBookingId).toList());
        result.setFirstStartTime(bookableOccurrences.get(0).getStartTime());
        result.setLastEndTime(bookableOccurrences.get(bookableOccurrences.size() - 1).getEndTime());
        return result;
    }

    private CoursePlanSummary toCoursePlanSummary(ActivityPlan plan, Long userId) {
        List<ActivityOccurrence> occurrences = activityOccurrenceRepository.findByPlanIdOrderByStartTimeAsc(plan.getId()).stream()
                .filter(item -> USER_VISIBLE_OCCURRENCE_STATUSES.contains(item.getOccurrenceStatus()))
                .toList();
        List<Long> occurrenceIds = occurrences.stream().map(ActivityOccurrence::getId).toList();
        List<ActivityBooking> existing = occurrenceIds.isEmpty()
                ? List.of()
                : activityBookingRepository.findByUserIdAndOccurrenceIdInAndBookingStatusIn(userId, occurrenceIds, EXISTING_BOOKING_STATUSES);
        CoursePlanSummary summary = new CoursePlanSummary();
        summary.setPlanId(plan.getId());
        summary.setPlanCode(plan.getPlanCode());
        summary.setTitle(plan.getTitle());
        summary.setCategory(plan.getCategory());
        summary.setTemplateId(plan.getTemplateId());
        summary.setTemplateName(plan.getTemplateName());
        summary.setVenueId(plan.getVenueId());
        summary.setVenueName(plan.getVenueName());
        summary.setBuildingName(plan.getBuildingName());
        summary.setRoomNo(plan.getRoomNo());
        summary.setInstructorName(plan.getInstructorName());
        summary.setOrganizerName(plan.getOrganizerName());
        summary.setStartDate(plan.getStartDate());
        summary.setEndDate(plan.getEndDate());
        summary.setStartClock(plan.getStartClock());
        summary.setEndClock(plan.getEndClock());
        summary.setCapacityTotal(plan.getCapacityTotal());
        summary.setSessionCount(occurrences.size());
        summary.setTotalHours(occurrences.stream()
                .filter(item -> item.getStartTime() != null && item.getEndTime() != null)
                .mapToDouble(item -> ChronoUnit.MINUTES.between(item.getStartTime(), item.getEndTime()) / 60.0)
                .sum());
        summary.setRemainingCapacity(occurrences.stream()
                .mapToInt(item -> Math.max(defaultIfNull(item.getCapacityTotal(), 0) - defaultIfNull(item.getCapacityBooked(), 0), 0))
                .min()
                .orElse(Math.max(defaultIfNull(plan.getCapacityTotal(), 0), 0)));
        summary.setEnrolled(!existing.isEmpty());
        summary.setCanEnroll(!summary.isEnrolled()
                && !occurrences.isEmpty()
                && summary.getRemainingCapacity() > 0
                && "PUBLISHED".equalsIgnoreCase(plan.getPublishStatus())
                && "ACTIVE".equalsIgnoreCase(plan.getPlanStatus()));
        summary.setStatus(summary.isEnrolled() ? "ENROLLED" : (summary.isCanEnroll() ? "OPEN" : (summary.getRemainingCapacity() <= 0 ? "FULL" : "CLOSED")));
        summary.setFirstStartTime(occurrences.isEmpty() ? null : occurrences.get(0).getStartTime());
        summary.setLastEndTime(occurrences.isEmpty() ? null : occurrences.get(occurrences.size() - 1).getEndTime());
        return summary;
    }

    private CourseEnrollmentSummary toCourseEnrollmentSummary(Long planId, List<ActivityBooking> bookings) {
        ActivityPlan plan = activityPlanRepository.findById(planId).orElse(null);
        if (plan == null || !"RECURRING".equalsIgnoreCase(plan.getPlanType())) {
            return null;
        }
        CourseEnrollmentSummary summary = new CourseEnrollmentSummary();
        summary.setPlanId(plan.getId());
        summary.setTitle(plan.getTitle());
        summary.setCategory(plan.getCategory());
        summary.setVenueName(plan.getVenueName());
        summary.setInstructorName(plan.getInstructorName());
        summary.setBookingStatus(bookings.stream().anyMatch(item -> "BOOKED".equals(item.getBookingStatus())) ? "BOOKED" : bookings.get(0).getBookingStatus());
        summary.setBookingIds(bookings.stream().map(ActivityBooking::getId).toList());
        summary.setBookedOccurrenceCount(bookings.size());
        summary.setEnrolledAt(bookings.stream().map(ActivityBooking::getBookedAt).filter(Objects::nonNull).min(LocalDateTime::compareTo).orElse(null));
        summary.setFirstStartTime(bookings.stream().map(ActivityBooking::getOccurrenceStartTime).filter(Objects::nonNull).min(LocalDateTime::compareTo).orElse(null));
        summary.setLastEndTime(bookings.stream().map(ActivityBooking::getOccurrenceEndTime).filter(Objects::nonNull).max(LocalDateTime::compareTo).orElse(null));
        return summary;
    }

    private void copyCourseSummary(CoursePlanSummary source, CoursePlanDetail target) {
        target.setPlanId(source.getPlanId());
        target.setPlanCode(source.getPlanCode());
        target.setTitle(source.getTitle());
        target.setCategory(source.getCategory());
        target.setTemplateId(source.getTemplateId());
        target.setTemplateName(source.getTemplateName());
        target.setVenueId(source.getVenueId());
        target.setVenueName(source.getVenueName());
        target.setBuildingName(source.getBuildingName());
        target.setRoomNo(source.getRoomNo());
        target.setInstructorName(source.getInstructorName());
        target.setOrganizerName(source.getOrganizerName());
        target.setStartDate(source.getStartDate());
        target.setEndDate(source.getEndDate());
        target.setStartClock(source.getStartClock());
        target.setEndClock(source.getEndClock());
        target.setCapacityTotal(source.getCapacityTotal());
        target.setSessionCount(source.getSessionCount());
        target.setTotalHours(source.getTotalHours());
        target.setRemainingCapacity(source.getRemainingCapacity());
        target.setStatus(source.getStatus());
        target.setCanEnroll(source.isCanEnroll());
        target.setEnrolled(source.isEnrolled());
        target.setFirstStartTime(source.getFirstStartTime());
        target.setLastEndTime(source.getLastEndTime());
    }

    private ActivityPlan requireCoursePlan(Long planId) {
        ActivityPlan plan = activityPlanRepository.findById(planId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_NOT_FOUND, "课程不存在"));
        if (!"RECURRING".equalsIgnoreCase(plan.getPlanType())) {
            throw new BizException(HttpStatus.NOT_FOUND,
                    ErrorCodes.ACTIVITY_PLAN_NOT_FOUND, "课程不存在");
        }
        if (!"PUBLISHED".equalsIgnoreCase(plan.getPublishStatus()) || !"ACTIVE".equalsIgnoreCase(plan.getPlanStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "课程暂未开放报名");
        }
        return plan;
    }

    private void applyReminderStatus(BookingSummary summary, Long bookingId) {
        ReminderStatusView status = resolveReminderStatus(bookingId);
        summary.setReminderStatus(status.status());
        summary.setReminderStatusText(status.statusText());
        summary.setReminderAuthStatus(status.authStatus());
        summary.setReminderEnabled(status.enabled());
        summary.setReminderNotifiedAt(status.notifiedAt());
    }

    private void applyReminderStatus(BookingDetail detail, Long bookingId) {
        ReminderStatusView status = resolveReminderStatus(bookingId);
        detail.setReminderStatus(status.status());
        detail.setReminderStatusText(status.statusText());
        detail.setReminderAuthStatus(status.authStatus());
        detail.setReminderEnabled(status.enabled());
        detail.setReminderNotifiedAt(status.notifiedAt());
    }

    private ReminderStatusView resolveReminderStatus(Long bookingId) {
        Optional<WechatBookingReminderPreference> preferenceOpt = wechatBookingReminderPreferenceRepository.findByBookingId(bookingId);
        if (preferenceOpt.isEmpty()) {
            return new ReminderStatusView("NOT_ENABLED", "未开启提醒", null, false, null);
        }
        WechatBookingReminderPreference preference = preferenceOpt.get();
        boolean enabled = preference.getEnabledFlag() != null && preference.getEnabledFlag() == 1;
        if (preference.getNotifiedAt() != null) {
            return new ReminderStatusView("SENT", "已发送", preference.getAuthStatus(), enabled, preference.getNotifiedAt());
        } else if (enabled && "ACCEPT".equalsIgnoreCase(preference.getAuthStatus())) {
            return new ReminderStatusView("ENABLED", "已开启提醒", preference.getAuthStatus(), true, null);
        } else if ("REJECT".equalsIgnoreCase(preference.getAuthStatus()) || "BAN".equalsIgnoreCase(preference.getAuthStatus())
                || "FILTER".equalsIgnoreCase(preference.getAuthStatus()) || "SYSTEM_ERROR".equalsIgnoreCase(preference.getAuthStatus())) {
            return new ReminderStatusView("AUTH_REQUIRED", "授权不足", preference.getAuthStatus(), false, null);
        }
        return new ReminderStatusView("NOT_ENABLED", "未开启提醒", preference.getAuthStatus(), false, null);
    }

    private BookingResult createBookingInternal(UserAccount user, CreateBookingCommand command) {
        ActivityOccurrence occurrence = requireOccurrence(command.getOccurrenceId());
        int seatCount = normalizeSeatCount(command.getSeatCount());
        validateBookingBeforeCreate(user, occurrence, seatCount);

        ActivityBookingStockService.ReserveResult reserveResult = activityBookingStockService.reserve(occurrence, user.getId(), seatCount);
        boolean redisReserved = reserveResult.isSuccess();
        try {
            if (reserveResult.isDuplicated()) {
                throw new BizException(HttpStatus.CONFLICT,
                        ErrorCodes.ACTIVITY_BOOKING_ALREADY_EXISTS, "您已预约过该场次");
            }
            if (reserveResult.isSoldOut()) {
                throw new BizException(HttpStatus.CONFLICT,
                        ErrorCodes.ACTIVITY_BOOKING_SOLD_OUT, "活动名额已满");
            }
            if (reserveResult.isNotBookable()) {
                throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "当前场次不可预约");
            }
            BookingResult result = transactionTemplate.execute(status ->
                    createBookingInTransaction(user, command, seatCount, reserveResult.isRedisUnavailable()));
            if (result == null) {
                throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "预约创建失败");
            }
            return result;
        } catch (RuntimeException ex) {
            if (redisReserved) {
                activityBookingStockService.release(occurrence, user.getId(), seatCount);
            }
            throw ex;
        }
    }

    private BookingResult createBookingInTransaction(UserAccount user,
                                                     CreateBookingCommand command,
                                                     int seatCount,
                                                     boolean dbOnlyMode) {
        ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(command.getOccurrenceId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        validateBookingBeforeCreate(user, occurrence, seatCount);
        if (activityBookingRepository.findByOccurrenceIdAndUserIdAndActiveBookingFlag(occurrence.getId(), user.getId(), 1).isPresent()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_ALREADY_EXISTS, "您已预约过该场次");
        }
        if (dbOnlyMode && occurrence.getCapacityBooked() + seatCount > occurrence.getCapacityTotal()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_SOLD_OUT, "活动名额已满");
        }

        int beforeBooked = occurrence.getCapacityBooked();
        occurrence.setCapacityBooked(beforeBooked + seatCount);
        applyOccurrenceStatusByCapacity(occurrence);
        ActivityOccurrence savedOccurrence = activityOccurrenceRepository.save(occurrence);

        ActivityBooking booking = new ActivityBooking();
        booking.setBookingNo(generateBookingNo());
        booking.setOccurrenceId(savedOccurrence.getId());
        booking.setPlanId(savedOccurrence.getPlanId());
        booking.setTemplateId(savedOccurrence.getTemplateId());
        booking.setVenueId(savedOccurrence.getVenueId());
        booking.setUserId(user.getId());
        booking.setUserName(user.getRealName());
        booking.setUserMobile(user.getMobile());
        booking.setOccurrenceTitle(savedOccurrence.getTitle());
        booking.setVenueName(savedOccurrence.getVenueName());
        booking.setOccurrenceStartTime(savedOccurrence.getStartTime());
        booking.setOccurrenceEndTime(savedOccurrence.getEndTime());
        booking.setSeatCount(seatCount);
        booking.setBookingStatus("BOOKED");
        booking.setActiveBookingFlag(1);
        booking.setBookingSource("WECHAT");
        booking.setClientRequestId(command.getClientRequestId());
        booking.setBookedAt(LocalDateTime.now());

        ActivityBooking savedBooking;
        try {
            savedBooking = activityBookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_ALREADY_EXISTS, "您已预约过该场次");
        }
        saveBookingLog(savedBooking, "CREATE", "ELDER", user.getId(), user.getRealName(), null);
        saveStockLog(savedOccurrence.getId(), savedBooking.getId(), user.getId(),
                "RESERVE", seatCount, beforeBooked, savedOccurrence.getCapacityBooked(),
                dbOnlyMode ? "DB_FALLBACK" : "REDIS", command.getClientRequestId(), null);
        refreshOccurrenceStock(savedOccurrence);
        invalidateWeekCache(savedOccurrence.getOccurrenceDate(), savedOccurrence.getVenueId());
        return toBookingResult(savedBooking, savedOccurrence);
    }

    private BookingSummary cancelBookingInternal(UserAccount user, Long bookingId, CancelBookingCommand command) {
        BookingSummary result = transactionTemplate.execute(status -> cancelBookingInTransaction(user, bookingId, command));
        if (result == null) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "预约取消失败");
        }
        return result;
    }

    private BookingSummary cancelBookingInTransaction(UserAccount user, Long bookingId, CancelBookingCommand command) {
        ActivityBooking booking = activityBookingRepository.findWithLockById(bookingId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在"));
        if (!Objects.equals(booking.getUserId(), user.getId())) {
            throw new BizException(HttpStatus.NOT_FOUND,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_FOUND, "预约记录不存在");
        }
        if (!ACTIVE_BOOKING_STATUSES.contains(booking.getBookingStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_STATUS_INVALID, "当前预约状态不可取消");
        }

        ActivityOccurrence occurrence = activityOccurrenceRepository.findWithLockById(booking.getOccurrenceId())
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
        validateBookingCancelable(occurrence);

        int beforeBooked = occurrence.getCapacityBooked();
        occurrence.setCapacityBooked(Math.max(occurrence.getCapacityBooked() - booking.getSeatCount(), 0));
        booking.setBookingStatus("CANCELLED");
        booking.setActiveBookingFlag(null);
        booking.setCancelledAt(LocalDateTime.now());
        booking.setCancelReason(trimToNull(command.getReason()));
        applyOccurrenceStatusByCapacity(occurrence);

        ActivityOccurrence savedOccurrence = activityOccurrenceRepository.save(occurrence);
        ActivityBooking savedBooking = activityBookingRepository.save(booking);
        saveBookingLog(savedBooking, "CANCEL", "ELDER", user.getId(), user.getRealName(), booking.getCancelReason());
        saveStockLog(savedOccurrence.getId(), savedBooking.getId(), user.getId(),
                "RELEASE", booking.getSeatCount(), beforeBooked, savedOccurrence.getCapacityBooked(),
                "DB", command.getClientRequestId(), booking.getCancelReason());
        qrCodeTicketService.invalidateBookingCodes(List.of(savedBooking.getId()), "BOOKING_CANCELLED");
        activityBookingStockService.release(savedOccurrence, user.getId(), booking.getSeatCount());
        activityBookingStockService.evictOccurrenceUserMarker(savedOccurrence.getId(), user.getId());
        refreshOccurrenceStock(savedOccurrence);
        invalidateWeekCache(savedOccurrence.getOccurrenceDate(), savedOccurrence.getVenueId());
        return toBookingSummary(savedBooking);
    }

    private void validateBookingBeforeCreate(UserAccount user, ActivityOccurrence occurrence, int seatCount) {
        if (!USER_VISIBLE_OCCURRENCE_STATUSES.contains(occurrence.getOccurrenceStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "当前场次不可预约");
        }
        if (occurrence.getRealNameRequired() != null && occurrence.getRealNameRequired() == 1 && trimToNull(user.getRealName()) == null) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "当前场次要求实名后方可预约");
        }
        if ((occurrence.getAllowGroupBooking() == null || occurrence.getAllowGroupBooking() != 1) && seatCount > 1) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "当前场次不支持多人预约");
        }
        if (occurrence.getAllowGroupBooking() != null && occurrence.getAllowGroupBooking() == 1
                && seatCount > defaultIfNull(occurrence.getMaxGroupSize(), 1)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "预约人数超过当前规则允许的上限");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(occurrence.getBookingOpenTime())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "预约尚未开始");
        }
        if (now.isAfter(occurrence.getBookingCloseTime())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_NOT_BOOKABLE, "该场次已过预约截止时间");
        }
        if (activityBookingRepository.findByOccurrenceIdAndUserIdAndActiveBookingFlag(occurrence.getId(), user.getId(), 1).isPresent()) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_ALREADY_EXISTS, "您已预约过该场次");
        }
        if (occurrence.getAllowUserOverlapBooking() == null || occurrence.getAllowUserOverlapBooking() != 1) {
            boolean hasTimeConflict = activityBookingRepository.existsByUserIdAndBookingStatusInAndOccurrenceStartTimeLessThanAndOccurrenceEndTimeGreaterThan(
                    user.getId(), ACTIVE_BOOKING_STATUSES, occurrence.getEndTime(), occurrence.getStartTime());
            if (hasTimeConflict) {
                throw new BizException(HttpStatus.CONFLICT,
                        ErrorCodes.ACTIVITY_BOOKING_TIME_CONFLICT, "您在该时间段已有其他预约");
            }
        }
    }

    private void validateBookingCancelable(ActivityOccurrence occurrence) {
        if (occurrence.getAllowCancel() == null || occurrence.getAllowCancel() != 1) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_STATUS_INVALID, "当前场次不允许取消预约");
        }
        if (LocalDateTime.now().isAfter(occurrence.getCancelDeadlineTime())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_BOOKING_CANCEL_DEADLINE_EXCEEDED, "已过取消截止时间");
        }
    }

    private boolean canCancelBooking(ActivityBooking booking, ActivityOccurrence occurrence) {
        return ACTIVE_BOOKING_STATUSES.contains(booking.getBookingStatus())
                && occurrence.getAllowCancel() != null
                && occurrence.getAllowCancel() == 1
                && !LocalDateTime.now().isAfter(occurrence.getCancelDeadlineTime());
    }

    private int normalizeSeatCount(Integer seatCount) {
        return seatCount == null || seatCount <= 0 ? 1 : seatCount;
    }

    private ConflictItem buildConflictItem(String type, CandidateSlot candidate, ActivityOccurrence occurrence) {
        ConflictItem item = new ConflictItem();
        item.setConflictType(type);
        item.setDate(candidate.getOccurrenceDate());
        item.setStartTime(candidate.getStartTime());
        item.setEndTime(candidate.getEndTime());
        item.setRelatedOccurrenceId(occurrence.getId());
        item.setRelatedOccurrenceTitle(occurrence.getTitle());
        item.setRelatedVenueName(occurrence.getVenueName());
        item.setRelatedInstructorName(occurrence.getInstructorName());
        return item;
    }

    private ConflictItem buildVenueBlockConflictItem(CandidateSlot candidate, VenueBlock block) {
        ConflictItem item = new ConflictItem();
        item.setConflictType("VENUE_BLOCK");
        item.setDate(candidate.getOccurrenceDate());
        item.setStartTime(candidate.getStartTime());
        item.setEndTime(candidate.getEndTime());
        item.setRelatedVenueName(block.getVenueName());
        item.setRelatedBlockId(block.getId());
        item.setRelatedBlockType(block.getBlockType());
        item.setRelatedBlockName(block.getBlockName());
        item.setRelatedReason(block.getReason());
        item.setSuggestion("该时间段已封场，请调整排课时间或先处理封场安排");
        return item;
    }

    private PreviewItem buildPreviewItem(CandidateSlot candidate) {
        PreviewItem item = new PreviewItem();
        item.setDate(candidate.getOccurrenceDate());
        item.setStartTime(candidate.getStartTime());
        item.setEndTime(candidate.getEndTime());
        return item;
    }

    private PlanCreateResult buildPlanResult(ActivityPlan plan, List<ActivityOccurrence> occurrences, int skippedCount) {
        PlanCreateResult result = new PlanCreateResult();
        result.setPlanId(plan.getId());
        result.setPlanCode(plan.getPlanCode());
        result.setGeneratedCount(occurrences.size());
        result.setSkippedCount(skippedCount);
        result.setOccurrenceIds(occurrences.stream().map(ActivityOccurrence::getId).toList());
        return result;
    }

    private ActivityPlan requirePlan(Long planId) {
        if (planId == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "planId不能为空");
        }
        return activityPlanRepository.findById(planId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_NOT_FOUND, "编排计划不存在"));
    }

    private ActivityPlanSummary toPlanSummary(ActivityPlan plan, List<ActivityOccurrence> occurrences) {
        ActivityPlanSummary summary = new ActivityPlanSummary();
        summary.setPlanId(plan.getId());
        summary.setPlanCode(plan.getPlanCode());
        summary.setPlanType(plan.getPlanType());
        summary.setTemplateId(plan.getTemplateId());
        summary.setTemplateCode(plan.getTemplateCode());
        summary.setTemplateName(plan.getTemplateName());
        summary.setTitle(plan.getTitle());
        summary.setCategory(plan.getCategory());
        summary.setTimetableTemplateId(plan.getTimetableTemplateId());
        summary.setTimetableTemplateName(plan.getTimetableTemplateName());
        summary.setTimetableSlotId(plan.getTimetableSlotId());
        summary.setTimetableSlotName(plan.getTimetableSlotName());
        summary.setVenueId(plan.getVenueId());
        summary.setVenueName(plan.getVenueName());
        summary.setBuildingName(plan.getBuildingName());
        summary.setRoomNo(plan.getRoomNo());
        summary.setInstructorName(plan.getInstructorName());
        summary.setOrganizerName(plan.getOrganizerName());
        summary.setBookingRuleId(plan.getBookingRuleId());
        summary.setBookingRuleName(plan.getBookingRuleName());
        summary.setStartDate(plan.getStartDate());
        summary.setEndDate(plan.getEndDate());
        summary.setStartClock(plan.getStartClock());
        summary.setEndClock(plan.getEndClock());
        summary.setCapacityTotal(plan.getCapacityTotal());
        summary.setPublishStatus(normalizePublishStatus(plan));
        summary.setPlanStatus(normalizePlanStatus(plan));
        summary.setOccurrenceSummary(buildPlanOccurrenceSummary(occurrences));
        summary.setNextOccurrenceStartTime(findNextOccurrenceStartTime(occurrences));
        summary.setLastOccurrenceEndTime(findLastOccurrenceEndTime(occurrences));
        summary.setCreatedAt(plan.getCreatedAt());
        summary.setUpdatedAt(plan.getUpdatedAt());
        return summary;
    }

    private ActivityPlanDetail buildPlanDetail(ActivityPlan plan,
                                               List<ActivityOccurrence> occurrences,
                                               List<ActivityPlanRecurrence> recurrences) {
        ActivityPlanSummary summary = toPlanSummary(plan, occurrences);
        ActivityPlanDetail detail = new ActivityPlanDetail();
        detail.setPlanId(summary.getPlanId());
        detail.setPlanCode(summary.getPlanCode());
        detail.setPlanType(summary.getPlanType());
        detail.setTemplateId(summary.getTemplateId());
        detail.setTemplateCode(summary.getTemplateCode());
        detail.setTemplateName(summary.getTemplateName());
        detail.setTitle(summary.getTitle());
        detail.setCategory(summary.getCategory());
        detail.setVenueId(summary.getVenueId());
        detail.setVenueName(summary.getVenueName());
        detail.setBuildingName(summary.getBuildingName());
        detail.setRoomNo(summary.getRoomNo());
        detail.setInstructorName(summary.getInstructorName());
        detail.setOrganizerName(summary.getOrganizerName());
        detail.setBookingRuleId(summary.getBookingRuleId());
        detail.setBookingRuleName(summary.getBookingRuleName());
        detail.setStartDate(summary.getStartDate());
        detail.setEndDate(summary.getEndDate());
        detail.setStartClock(summary.getStartClock());
        detail.setEndClock(summary.getEndClock());
        detail.setCapacityTotal(summary.getCapacityTotal());
        detail.setPublishStatus(summary.getPublishStatus());
        detail.setPlanStatus(summary.getPlanStatus());
        detail.setOccurrenceSummary(summary.getOccurrenceSummary());
        detail.setNextOccurrenceStartTime(summary.getNextOccurrenceStartTime());
        detail.setLastOccurrenceEndTime(summary.getLastOccurrenceEndTime());
        detail.setCreatedAt(summary.getCreatedAt());
        detail.setUpdatedAt(summary.getUpdatedAt());
        detail.setAllowWaiting(plan.getAllowWaiting());
        detail.setAllowCancel(plan.getAllowCancel());
        detail.setRealNameRequired(plan.getRealNameRequired());
        detail.setApprovalMode(plan.getApprovalMode());
        detail.setAllowUserOverlapBooking(plan.getAllowUserOverlapBooking());
        detail.setAllowGroupBooking(plan.getAllowGroupBooking());
        detail.setMaxGroupSize(plan.getMaxGroupSize());
        detail.setBookingOpenMinutesBefore(plan.getBookingOpenMinutesBefore());
        detail.setBookingCloseMinutesBefore(plan.getBookingCloseMinutesBefore());
        detail.setCancelDeadlineMinutesBefore(plan.getCancelDeadlineMinutesBefore());
        detail.setNotice(plan.getNotice());
        detail.setRemark(plan.getRemark());
        detail.setRecurrences(recurrences.stream().map(this::toPlanRecurrenceItem).toList());
        return detail;
    }

    private PlanRecurrenceItem toPlanRecurrenceItem(ActivityPlanRecurrence recurrence) {
        PlanRecurrenceItem item = new PlanRecurrenceItem();
        item.setRecurrenceId(recurrence.getId());
        item.setRecurrenceType(recurrence.getRecurrenceType());
        item.setDayOfWeek(recurrence.getDayOfWeek());
        item.setIntervalWeeks(recurrence.getIntervalWeeks());
        item.setRecurrenceStartDate(recurrence.getRecurrenceStartDate());
        item.setRecurrenceEndDate(recurrence.getRecurrenceEndDate());
        return item;
    }

    private PlanOccurrenceSummary buildPlanOccurrenceSummary(List<ActivityOccurrence> occurrences) {
        PlanOccurrenceSummary summary = new PlanOccurrenceSummary();
        summary.setTotalCount(occurrences.size());
        LocalDateTime now = LocalDateTime.now();
        int bookedSeats = 0;
        for (ActivityOccurrence occurrence : occurrences) {
            bookedSeats += defaultIfNull(occurrence.getCapacityBooked(), 0);
            String status = trimToNull(occurrence.getOccurrenceStatus());
            if ("PUBLISHED".equalsIgnoreCase(status)) {
                summary.setPublishedCount(summary.getPublishedCount() + 1);
            } else if ("FULL".equalsIgnoreCase(status)) {
                summary.setFullCount(summary.getFullCount() + 1);
            } else if ("LOCKED".equalsIgnoreCase(status)) {
                summary.setLockedCount(summary.getLockedCount() + 1);
            } else if ("DRAFT".equalsIgnoreCase(status)) {
                summary.setDraftCount(summary.getDraftCount() + 1);
            } else if ("CANCELLED".equalsIgnoreCase(status)) {
                summary.setCancelledCount(summary.getCancelledCount() + 1);
            } else if ("FINISHED".equalsIgnoreCase(status)) {
                summary.setFinishedCount(summary.getFinishedCount() + 1);
            }
            if (occurrence.getStartTime() != null && occurrence.getStartTime().isAfter(now)) {
                summary.setFutureCount(summary.getFutureCount() + 1);
            }
        }
        summary.setBookedSeatCount(bookedSeats);
        return summary;
    }

    private LocalDateTime findNextOccurrenceStartTime(List<ActivityOccurrence> occurrences) {
        LocalDateTime now = LocalDateTime.now();
        return occurrences.stream()
                .map(ActivityOccurrence::getStartTime)
                .filter(Objects::nonNull)
                .filter(item -> item.isAfter(now))
                .min(LocalDateTime::compareTo)
                .orElse(null);
    }

    private LocalDateTime findLastOccurrenceEndTime(List<ActivityOccurrence> occurrences) {
        return occurrences.stream()
                .map(ActivityOccurrence::getEndTime)
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);
    }

    private ActivityTemplate requireTemplate(Long templateId) {
        if (templateId == null) {
            throw new BizException("请选择活动模板");
        }
        ActivityTemplate template = activityTemplateRepository.findById(templateId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_TEMPLATE_NOT_FOUND, "活动模板不存在"));
        if (template.getStatus() == null || template.getStatus() != 1) {
            throw new BizException("活动模板已停用");
        }
        return template;
    }

    private ActivityBookingRule resolveEffectiveBookingRule(Long explicitBookingRuleId,
                                                            ActivityTemplate template,
                                                            String scene) {
        if (explicitBookingRuleId != null) {
            return activityBookingRuleService.requireEnabledRule(explicitBookingRuleId, scene);
        }
        if (template.getBookingRuleId() != null) {
            return activityBookingRuleService.requireEnabledRule(template.getBookingRuleId(), scene);
        }
        return null;
    }

    private void applyBookingRuleSnapshot(ActivityPlan plan,
                                          ActivityTemplate template,
                                          ActivityBookingRule bookingRule,
                                          Integer explicitAllowWaiting,
                                          Integer explicitBookingOpenMinutesBefore,
                                          Integer explicitBookingCloseMinutesBefore,
                                          Integer explicitCancelDeadlineMinutesBefore) {
        plan.setBookingRuleId(bookingRule == null ? null : bookingRule.getId());
        plan.setBookingRuleName(bookingRule == null ? null : bookingRule.getRuleName());
        plan.setAllowWaiting(explicitAllowWaiting != null
                ? explicitAllowWaiting
                : bookingRule != null
                ? defaultIfNull(bookingRule.getAllowWaiting(), template.getAllowWaiting())
                : defaultIfNull(template.getAllowWaiting(), 0));
        plan.setAllowCancel(bookingRule != null ? defaultIfNull(bookingRule.getAllowCancel(), 1) : 1);
        plan.setRealNameRequired(bookingRule != null ? defaultIfNull(bookingRule.getRealNameRequired(), 1) : 1);
        plan.setApprovalMode(bookingRule != null && trimToNull(bookingRule.getApprovalMode()) != null
                ? bookingRule.getApprovalMode().trim().toUpperCase()
                : "AUTO");
        plan.setAllowUserOverlapBooking(bookingRule != null
                ? defaultIfNull(bookingRule.getAllowUserOverlapBooking(), 0)
                : defaultIfNull(template.getAllowUserTimeConflict(), 0));
        plan.setAllowGroupBooking(bookingRule != null ? defaultIfNull(bookingRule.getAllowGroupBooking(), 0) : 0);
        plan.setMaxGroupSize(bookingRule != null ? defaultIfNull(bookingRule.getMaxGroupSize(), 1) : 1);
        plan.setBookingOpenMinutesBefore(explicitBookingOpenMinutesBefore != null
                ? explicitBookingOpenMinutesBefore
                : bookingRule != null
                ? Math.max(defaultIfNull(bookingRule.getAdvanceBookingDays(), 7), 0) * 24 * 60
                : defaultIfNull(template.getBookingOpenMinutesBefore(), 10080));
        plan.setBookingCloseMinutesBefore(explicitBookingCloseMinutesBefore != null
                ? explicitBookingCloseMinutesBefore
                : defaultIfNull(template.getBookingCloseMinutesBefore(), 30));
        plan.setCancelDeadlineMinutesBefore(explicitCancelDeadlineMinutesBefore != null
                ? explicitCancelDeadlineMinutesBefore
                : bookingRule != null
                ? (defaultIfNull(bookingRule.getAllowCancel(), 1) == 1 ? defaultIfNull(bookingRule.getCancelDeadlineMinutes(), 120) : 0)
                : defaultIfNull(template.getCancelDeadlineMinutesBefore(), 60));
    }

    private Venue requireVenue(Long venueId, boolean recurringRequired) {
        if (venueId == null) {
            throw new BizException("请选择活动场地");
        }
        Venue venue = venueRepository.findById(venueId).orElseThrow(() -> new BizException("场地不存在"));
        if (venue.getStatus() == null || venue.getStatus() != 1) {
            throw new BizException("场地已停用");
        }
        if (Boolean.TRUE.equals(recurringRequired) && (venue.getSupportsRecurring() == null || venue.getSupportsRecurring() != 1)) {
            throw new BizException("该场地当前不支持长期排课");
        }
        return venue;
    }

    private ActivityOccurrence requireOccurrence(Long occurrenceId) {
        if (occurrenceId == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "occurrenceId不能为空");
        }
        return activityOccurrenceRepository.findById(occurrenceId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_OCCURRENCE_NOT_FOUND, "活动场次不存在"));
    }

    private void validateOccurrenceCancelable(ActivityOccurrence occurrence) {
        LocalDateTime now = LocalDateTime.now();
        String status = trimToNull(occurrence.getOccurrenceStatus()) == null
                ? ""
                : occurrence.getOccurrenceStatus().trim().toUpperCase();
        if ("CANCELLED".equals(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次已取消，不可重复取消");
        }
        if ("FINISHED".equals(status) || occurrence.getEndTime() == null || !occurrence.getEndTime().isAfter(now)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "已结束场次不允许取消");
        }
        if (!MANAGEABLE_OCCURRENCE_STATUSES.contains(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次状态不允许取消");
        }
    }

    private void validateOccurrenceReschedulable(ActivityOccurrence occurrence) {
        LocalDateTime now = LocalDateTime.now();
        String status = trimToNull(occurrence.getOccurrenceStatus()) == null
                ? ""
                : occurrence.getOccurrenceStatus().trim().toUpperCase();
        if ("CANCELLED".equals(status) || "FINISHED".equals(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次状态不允许改期");
        }
        if (occurrence.getStartTime() == null || !occurrence.getStartTime().isAfter(now)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "已开始场次不允许改期");
        }
        if (!MANAGEABLE_OCCURRENCE_STATUSES.contains(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次状态不允许改期");
        }
    }

    private void validateOccurrenceReplaceable(ActivityOccurrence occurrence) {
        LocalDateTime now = LocalDateTime.now();
        String status = trimToNull(occurrence.getOccurrenceStatus()) == null
                ? ""
                : occurrence.getOccurrenceStatus().trim().toUpperCase();
        if ("CANCELLED".equals(status) || "FINISHED".equals(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次状态不允许替换");
        }
        if (occurrence.getStartTime() == null || !occurrence.getStartTime().isAfter(now)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "已开始场次不允许替换");
        }
        if (!MANAGEABLE_OCCURRENCE_STATUSES.contains(status)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_OCCURRENCE_STATUS_INVALID, "当前场次状态不允许替换");
        }
    }

    private void validateOccurrenceTimeRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null || endTime == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.BAD_REQUEST, "开始时间和结束时间不能为空");
        }
        if (!endTime.isAfter(startTime)) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_OCCURRENCE_DATE_RANGE_INVALID, "结束时间必须晚于开始时间");
        }
    }

    private LocalDateTime shiftTime(LocalDateTime previousStartTime,
                                    LocalDateTime previousWindowTime,
                                    LocalDateTime newStartTime) {
        return previousWindowTime == null ? null : newStartTime.plus(Duration.between(previousStartTime, previousWindowTime));
    }

    private ActivityPlan buildReplacementPlan(ActivityOccurrence oldOccurrence,
                                              ActivityTemplate template,
                                              Venue venue,
                                              ReplaceOccurrencePayload payload,
                                              String reason) {
        ActivityPlan plan = new ActivityPlan();
        plan.setPlanCode(generatePlanCode());
        plan.setPlanType("ONE_OFF");
        plan.setTemplateId(template.getId());
        plan.setTemplateCode(template.getTemplateCode());
        plan.setTemplateName(template.getName());
        plan.setTitle(trimToNull(payload.getTitle()) == null ? template.getName() : payload.getTitle().trim());
        plan.setCategory(template.getCategory());
        fillVenueInfo(plan, venue);
        plan.setInstructorName(oldOccurrence.getInstructorName());
        plan.setOrganizerName(oldOccurrence.getOrganizerName());
        plan.setBookingRuleId(oldOccurrence.getBookingRuleId());
        plan.setBookingRuleName(oldOccurrence.getBookingRuleName());
        plan.setStartDate(payload.getStartTime().toLocalDate());
        plan.setEndDate(payload.getEndTime().toLocalDate());
        plan.setStartClock(payload.getStartTime().toLocalTime().truncatedTo(ChronoUnit.SECONDS).toString());
        plan.setEndClock(payload.getEndTime().toLocalTime().truncatedTo(ChronoUnit.SECONDS).toString());
        plan.setCapacityTotal(resolveCapacity(payload.getCapacityTotal(), template.getDefaultCapacity(), venue.getCapacity()));
        plan.setAllowWaiting(oldOccurrence.getAllowWaiting());
        plan.setAllowCancel(oldOccurrence.getAllowCancel());
        plan.setRealNameRequired(oldOccurrence.getRealNameRequired());
        plan.setApprovalMode(oldOccurrence.getApprovalMode());
        plan.setAllowUserOverlapBooking(oldOccurrence.getAllowUserOverlapBooking());
        plan.setAllowGroupBooking(oldOccurrence.getAllowGroupBooking());
        plan.setMaxGroupSize(oldOccurrence.getMaxGroupSize());
        plan.setBookingOpenMinutesBefore(Math.max((int) ChronoUnit.MINUTES.between(oldOccurrence.getBookingOpenTime(), oldOccurrence.getStartTime()), 0));
        plan.setBookingCloseMinutesBefore(Math.max((int) ChronoUnit.MINUTES.between(oldOccurrence.getBookingCloseTime(), oldOccurrence.getStartTime()), 0));
        plan.setCancelDeadlineMinutesBefore(Math.max((int) ChronoUnit.MINUTES.between(oldOccurrence.getCancelDeadlineTime(), oldOccurrence.getStartTime()), 0));
        plan.setPublishStatus(resolveReplacementPublishStatus(oldOccurrence));
        plan.setPlanStatus("ACTIVE");
        plan.setLegacyStatus("ACTIVE");
        plan.setNotice(trimToNull(template.getNotice()) == null ? oldOccurrence.getNotice() : template.getNotice());
        plan.setRemark("替换来源场次:" + oldOccurrence.getOccurrenceCode() + (reason == null ? "" : "；原因:" + reason));
        return plan;
    }

    private void fillVenueInfo(ActivityPlan plan, Venue venue) {
        plan.setVenueId(venue.getId());
        plan.setVenueName(venue.getName());
        plan.setBuildingName(venue.getBuildingName());
        plan.setRoomNo(venue.getRoomNo());
    }

    private int resolveCapacity(Integer requestedCapacity, Integer templateCapacity, Integer venueCapacity) {
        int resolved = defaultIfNull(requestedCapacity, defaultIfNull(templateCapacity, 30));
        if (resolved <= 0) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_CAPACITY_INVALID, "场次容量必须大于0");
        }
        if (venueCapacity != null && venueCapacity > 0 && resolved > venueCapacity) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_CAPACITY_INVALID, "场次容量不能超过场地容量");
        }
        return resolved;
    }

    private void applyOccurrenceStatusByCapacity(ActivityOccurrence occurrence) {
        if ("CANCELLED".equals(occurrence.getOccurrenceStatus())
                || "LOCKED".equals(occurrence.getOccurrenceStatus())
                || "DRAFT".equals(occurrence.getOccurrenceStatus())
                || "FINISHED".equals(occurrence.getOccurrenceStatus())) {
            return;
        }
        if (occurrence.getCapacityBooked() >= occurrence.getCapacityTotal()) {
            occurrence.setOccurrenceStatus("FULL");
        } else {
            occurrence.setOccurrenceStatus("PUBLISHED");
        }
    }

    private String normalizePublishStatus(ActivityPlan plan) {
        String publishStatus = trimToNull(plan.getPublishStatus());
        if (publishStatus != null) {
            return publishStatus.toUpperCase();
        }
        return "PUBLISHED";
    }

    private String normalizePlanStatus(ActivityPlan plan) {
        if (plan.getEndDate() != null && plan.getEndDate().isBefore(LocalDate.now())) {
            return "FINISHED";
        }
        String planStatus = trimToNull(plan.getPlanStatus());
        if (planStatus != null) {
            return planStatus.toUpperCase();
        }
        String legacyStatus = trimToNull(plan.getLegacyStatus());
        if (legacyStatus != null && PLAN_STATUSES.contains(legacyStatus.toUpperCase())) {
            return legacyStatus.toUpperCase();
        }
        return "ACTIVE";
    }

    private String resolveCreatePublishStatus(String publishStatus) {
        String normalized = trimToNull(publishStatus);
        if (normalized == null) {
            return "PUBLISHED";
        }
        String upperCase = normalized.toUpperCase();
        if (!Set.of("DRAFT", "PUBLISHED").contains(upperCase)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "创建计划时发布状态仅支持 DRAFT 或 PUBLISHED");
        }
        return upperCase;
    }

    private String requirePlanPublishStatus(String publishStatus) {
        String normalized = trimToNull(publishStatus);
        if (normalized == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.BAD_REQUEST, "publishStatus不能为空");
        }
        String upperCase = normalized.toUpperCase();
        if (!PLAN_PUBLISH_STATUSES.contains(upperCase)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "publishStatus取值不合法");
        }
        return upperCase;
    }

    private String requireManualPlanStatus(String planStatus) {
        String normalized = trimToNull(planStatus);
        if (normalized == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.BAD_REQUEST, "planStatus不能为空");
        }
        String upperCase = normalized.toUpperCase();
        if (!MANUAL_PLAN_STATUS_TRANSITIONS.contains(upperCase)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "planStatus取值不合法");
        }
        return upperCase;
    }

    private void validatePlanStatusTransition(String currentPlanStatus, String targetPlanStatus) {
        if (Objects.equals(currentPlanStatus, targetPlanStatus)) {
            return;
        }
        if ("FINISHED".equals(currentPlanStatus) || "CANCELLED".equals(currentPlanStatus)) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "当前计划状态不允许此操作");
        }
        boolean valid = ("ACTIVE".equals(currentPlanStatus) && Set.of("PAUSED", "CANCELLED").contains(targetPlanStatus))
                || ("PAUSED".equals(currentPlanStatus) && Set.of("ACTIVE", "CANCELLED").contains(targetPlanStatus));
        if (!valid) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "当前计划状态不允许此操作");
        }
    }

    private int syncPlanOccurrences(ActivityPlan plan, String reason) {
        List<ActivityOccurrence> occurrences = activityOccurrenceRepository.findByPlanIdOrderByStartTimeAsc(plan.getId());
        if (occurrences.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        List<ActivityOccurrence> changed = new ArrayList<>();
        for (ActivityOccurrence occurrence : occurrences) {
            if (occurrence.getEndTime() != null
                    && !occurrence.getEndTime().isAfter(now)
                    && !"CANCELLED".equals(occurrence.getOccurrenceStatus())
                    && !"FINISHED".equals(occurrence.getOccurrenceStatus())) {
                occurrence.setOccurrenceStatus("FINISHED");
                changed.add(occurrence);
                continue;
            }
            if (occurrence.getStartTime() == null || !occurrence.getStartTime().isAfter(now)) {
                continue;
            }
            if ("CANCELLED".equals(occurrence.getOccurrenceStatus()) || "FINISHED".equals(occurrence.getOccurrenceStatus())) {
                continue;
            }
            String targetStatus = resolveManagedOccurrenceStatus(plan, occurrence);
            if (!Objects.equals(targetStatus, occurrence.getOccurrenceStatus())) {
                occurrence.setOccurrenceStatus(targetStatus);
                if ("CANCELLED".equals(targetStatus)) {
                    occurrence.setCancelReason(trimToNull(reason) == null ? "计划已取消" : trimToNull(reason));
                }
                changed.add(occurrence);
            }
        }
        if (changed.isEmpty()) {
            return 0;
        }
        activityOccurrenceRepository.saveAll(changed);
        for (ActivityOccurrence occurrence : changed) {
            refreshOccurrenceStock(occurrence);
            invalidateWeekCache(occurrence.getOccurrenceDate(), occurrence.getVenueId());
        }
        return changed.size();
    }

    private String resolveInitialOccurrenceStatus(ActivityPlan plan, ActivityOccurrence occurrence) {
        return resolveManagedOccurrenceStatus(plan, occurrence);
    }

    private String resolveManagedOccurrenceStatus(ActivityPlan plan, ActivityOccurrence occurrence) {
        String planStatus = normalizePlanStatus(plan);
        if ("CANCELLED".equals(planStatus)) {
            return "CANCELLED";
        }
        if ("PAUSED".equals(planStatus) || "FINISHED".equals(planStatus)) {
            return "LOCKED";
        }
        String publishStatus = normalizePublishStatus(plan);
        if ("DRAFT".equals(publishStatus)) {
            return "DRAFT";
        }
        if ("OFFLINE".equals(publishStatus)) {
            return "LOCKED";
        }
        return occurrence.getCapacityBooked() >= occurrence.getCapacityTotal() ? "FULL" : "PUBLISHED";
    }

    private String resolveReplacementPublishStatus(ActivityOccurrence occurrence) {
        String status = trimToNull(occurrence.getOccurrenceStatus()) == null
                ? "PUBLISHED"
                : occurrence.getOccurrenceStatus().trim().toUpperCase();
        if ("DRAFT".equals(status)) {
            return "DRAFT";
        }
        if ("LOCKED".equals(status)) {
            return "OFFLINE";
        }
        return "PUBLISHED";
    }

    private boolean matchPlanKeyword(ActivityPlan plan, String keyword) {
        if (isBlank(keyword)) {
            return true;
        }
        return contains(plan.getPlanCode(), keyword)
                || contains(plan.getTitle(), keyword)
                || contains(plan.getTemplateName(), keyword)
                || contains(plan.getVenueName(), keyword)
                || contains(plan.getInstructorName(), keyword)
                || contains(plan.getOrganizerName(), keyword)
                || contains(plan.getBookingRuleName(), keyword);
    }

    private PlanMutationResult buildPlanMutationResult(ActivityPlan plan,
                                                       String previousPublishStatus,
                                                       String previousPlanStatus,
                                                       int affectedOccurrenceCount,
                                                       boolean transitionApplied) {
        PlanMutationResult result = new PlanMutationResult();
        result.setPlanId(plan.getId());
        result.setPlanCode(plan.getPlanCode());
        result.setPreviousPublishStatus(previousPublishStatus);
        result.setPreviousPlanStatus(previousPlanStatus);
        result.setPublishStatus(normalizePublishStatus(plan));
        result.setPlanStatus(normalizePlanStatus(plan));
        result.setAffectedOccurrenceCount(affectedOccurrenceCount);
        result.setTransitionApplied(transitionApplied);
        result.setRemark(plan.getRemark());
        return result;
    }

    private Specification<ActivityOccurrence> buildOccurrenceSpecification(OccurrenceQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.getPlanId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("planId"), query.getPlanId()));
            }
            if (query.getTemplateId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("templateId"), query.getTemplateId()));
            }
            if (query.getVenueId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("venueId"), query.getVenueId()));
            }
            if (query.getStartDate() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurrenceDate"), query.getStartDate()));
            }
            if (query.getEndDate() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("occurrenceDate"), query.getEndDate()));
            }
            if (!isBlank(query.getStatus())) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("occurrenceStatus")), query.getStatus().trim().toUpperCase()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("occurrenceCode")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("buildingName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("roomNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("instructorName")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityOccurrence> buildUserOccurrenceSpecification(UserOccurrenceQuery query, Set<Long> alreadyBookedOccurrenceIds) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("occurrenceStatus").in(USER_VISIBLE_OCCURRENCE_STATUSES));
            if (query.getVenueId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("venueId"), query.getVenueId()));
            }
            if (query.getTemplateId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("templateId"), query.getTemplateId()));
            }
            String category = trimToNull(query.getCategory());
            if (category != null) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("category")), category.toUpperCase()));
            }
            LocalDate startDate = query.getStartDate() == null && query.getEndDate() == null ? LocalDate.now() : query.getStartDate();
            if (startDate != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurrenceDate"), startDate));
            }
            if (query.getEndDate() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("occurrenceDate"), query.getEndDate()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("category")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("buildingName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("roomNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("instructorName")), likeKeyword)
                ));
            }
            if (query.isOnlyBookable()) {
                LocalDateTime now = LocalDateTime.now();
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("bookingOpenTime"), now));
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("bookingCloseTime"), now));
                predicates.add(criteriaBuilder.lessThan(root.get("capacityBooked"), root.get("capacityTotal")));
                if (!alreadyBookedOccurrenceIds.isEmpty()) {
                    predicates.add(criteriaBuilder.not(root.get("id").in(alreadyBookedOccurrenceIds)));
                }
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityOccurrence> buildPublicOccurrenceSpecification(UserOccurrenceQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("occurrenceStatus").in(USER_VISIBLE_OCCURRENCE_STATUSES));
            if (query.getVenueId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("venueId"), query.getVenueId()));
            }
            if (query.getTemplateId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("templateId"), query.getTemplateId()));
            }
            String category = trimToNull(query.getCategory());
            if (category != null) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("category")), category.toUpperCase()));
            }
            LocalDate startDate = query.getStartDate() == null && query.getEndDate() == null ? LocalDate.now() : query.getStartDate();
            if (startDate != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurrenceDate"), startDate));
            }
            if (query.getEndDate() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("occurrenceDate"), query.getEndDate()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("category")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("buildingName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("roomNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("instructorName")), likeKeyword)
                ));
            }
            if (query.isOnlyBookable()) {
                LocalDateTime now = LocalDateTime.now();
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("bookingOpenTime"), now));
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("bookingCloseTime"), now));
                predicates.add(criteriaBuilder.lessThan(root.get("capacityBooked"), root.get("capacityTotal")));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityPlan> buildUserCoursePlanSpecification(CoursePlanQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("planType")), "RECURRING"));
            predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("publishStatus")), "PUBLISHED"));
            predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("planStatus")), "ACTIVE"));
            if (query.getVenueId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("venueId"), query.getVenueId()));
            }
            String category = trimToNull(query.getCategory());
            if (category != null) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("category")), category.toUpperCase()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("category")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("buildingName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("roomNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("instructorName")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityTemplate> buildTemplateSpecification(ActivityTemplateQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.getBookingRuleId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("bookingRuleId"), query.getBookingRuleId()));
            }
            if (query.getStatus() != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), query.getStatus()));
            }
            String category = trimToNull(query.getCategory());
            if (category != null) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("category")), category.toUpperCase()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateCode")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("category")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("tags")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("description")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("bookingRuleName")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityBooking> buildOccurrenceBookingSpecification(Long occurrenceId, BookingQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("occurrenceId"), occurrenceId));
            if (!isBlank(query.getBookingStatus())) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("bookingStatus")), query.getBookingStatus().trim().toUpperCase()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("bookingNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("userName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("userMobile")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("occurrenceTitle")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityBooking> buildUserBookingSpecification(Long userId, BookingQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("userId"), userId));
            if (!isBlank(query.getBookingStatus())) {
                predicates.add(criteriaBuilder.equal(criteriaBuilder.upper(root.get("bookingStatus")), query.getBookingStatus().trim().toUpperCase()));
            }
            if (query.getStartDate() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurrenceStartTime"), query.getStartDate().atStartOfDay()));
            }
            if (query.getEndDate() != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("occurrenceStartTime"), query.getEndDate().plusDays(1).atStartOfDay()));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("bookingNo")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("occurrenceTitle")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<ActivityPlan> buildPlanSpecification(PlanQuery query) {
        return (root, criteriaQuery, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.getTemplateId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("templateId"), query.getTemplateId()));
            }
            if (query.getVenueId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("venueId"), query.getVenueId()));
            }
            if (!isBlank(query.getPlanType())) {
                predicates.add(criteriaBuilder.equal(root.get("planType"), query.getPlanType().trim().toUpperCase()));
            }
            if (query.getStartDate() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("endDate"), query.getStartDate()));
            }
            if (query.getEndDate() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("startDate"), query.getEndDate()));
            }
            if (!isBlank(query.getPlanStatus())) {
                predicates.add(buildPlanStatusPredicate(query.getPlanStatus(), root, criteriaBuilder));
            }
            if (!isBlank(query.getPublishStatus())) {
                predicates.add(buildPublishStatusPredicate(query.getPublishStatus(), root, criteriaBuilder));
            }
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String likeKeyword = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("planCode")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("templateName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("venueName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("instructorName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("organizerName")), likeKeyword),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("bookingRuleName")), likeKeyword)
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Predicate buildPlanStatusPredicate(String planStatus,
                                               jakarta.persistence.criteria.Root<ActivityPlan> root,
                                               jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder) {
        String targetStatus = planStatus.trim().toUpperCase();
        Predicate finished = criteriaBuilder.lessThan(root.get("endDate"), LocalDate.now());
        if ("FINISHED".equals(targetStatus)) {
            return finished;
        }
        Predicate notFinished = criteriaBuilder.greaterThanOrEqualTo(root.get("endDate"), LocalDate.now());
        Predicate currentStatus = criteriaBuilder.equal(criteriaBuilder.upper(root.get("planStatus")), targetStatus);
        Predicate legacyStatus = criteriaBuilder.equal(criteriaBuilder.upper(root.get("legacyStatus")), targetStatus);
        if ("ACTIVE".equals(targetStatus)) {
            Predicate defaultActive = criteriaBuilder.and(
                    criteriaBuilder.isNull(root.get("planStatus")),
                    criteriaBuilder.or(
                            criteriaBuilder.isNull(root.get("legacyStatus")),
                            criteriaBuilder.equal(criteriaBuilder.upper(root.get("legacyStatus")), "ACTIVE")
                    )
            );
            return criteriaBuilder.and(notFinished, criteriaBuilder.or(currentStatus, legacyStatus, defaultActive));
        }
        return criteriaBuilder.and(notFinished, criteriaBuilder.or(currentStatus, legacyStatus));
    }

    private Predicate buildPublishStatusPredicate(String publishStatus,
                                                  jakarta.persistence.criteria.Root<ActivityPlan> root,
                                                  jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder) {
        String targetStatus = publishStatus.trim().toUpperCase();
        if ("PUBLISHED".equals(targetStatus)) {
            return criteriaBuilder.or(
                    criteriaBuilder.equal(criteriaBuilder.upper(root.get("publishStatus")), targetStatus),
                    criteriaBuilder.isNull(root.get("publishStatus"))
            );
        }
        return criteriaBuilder.equal(criteriaBuilder.upper(root.get("publishStatus")), targetStatus);
    }

    private Map<Long, List<ActivityOccurrence>> loadOccurrenceMap(List<ActivityPlan> plans) {
        if (plans.isEmpty()) {
            return Map.of();
        }
        List<Long> planIds = plans.stream().map(ActivityPlan::getId).toList();
        return activityOccurrenceRepository.findByPlanIdIn(planIds).stream()
                .collect(Collectors.groupingBy(ActivityOccurrence::getPlanId, LinkedHashMap::new, Collectors.toList()));
    }

    private List<Venue> loadTimetableVenues(Long venueId) {
        if (venueId != null) {
            return venueRepository.findById(venueId).map(List::of).orElse(List.of());
        }
        return venueRepository.findAll().stream()
                .filter(item -> item.getStatus() != null && item.getStatus() == 1)
                .sorted(Comparator.comparing(Venue::getBuildingName, Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(Venue::getFloorNo, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(Venue::getRoomNo, Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(Venue::getId))
                .toList();
    }

    private List<ActivityOccurrence> loadWeekOccurrences(LocalDate weekStart, LocalDate weekEnd, Long venueId) {
        return venueId == null
                ? activityOccurrenceRepository.findByOccurrenceDateBetweenOrderByVenueIdAscStartTimeAsc(weekStart, weekEnd)
                : activityOccurrenceRepository.findByOccurrenceDateBetweenAndVenueIdOrderByStartTimeAsc(weekStart, weekEnd, venueId);
    }

    private List<VenueBlock> loadWeekBlocks(LocalDate weekStart, LocalDate weekEnd, Long venueId) {
        LocalDateTime rangeStart = weekStart.atStartOfDay();
        LocalDateTime rangeEnd = weekEnd.plusDays(1).atStartOfDay();
        return venueBlockRepository.findByStatusAndStartTimeLessThanAndEndTimeGreaterThan(1, rangeEnd, rangeStart).stream()
                .filter(item -> venueId == null || Objects.equals(venueId, item.getVenueId()))
                .sorted(Comparator.comparing(VenueBlock::getVenueId)
                        .thenComparing(VenueBlock::getStartTime)
                        .thenComparing(VenueBlock::getId))
                .toList();
    }

    private void appendBlockToDayMap(Map<LocalDate, DayScheduleRow> dayMap,
                                     VenueBlock block,
                                     LocalDate weekStart,
                                     LocalDate weekEnd) {
        LocalDate startDate = block.getStartTime().toLocalDate().isBefore(weekStart) ? weekStart : block.getStartTime().toLocalDate();
        LocalDate endDate = block.getEndTime().minusSeconds(1).toLocalDate().isAfter(weekEnd)
                ? weekEnd
                : block.getEndTime().minusSeconds(1).toLocalDate();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            DayScheduleRow row = dayMap.get(cursor);
            if (row != null) {
                row.getItems().add(toTimetableBlockItem(block, cursor));
            }
            cursor = cursor.plusDays(1);
        }
    }

    private TimetableItem toTimetableBlockItem(VenueBlock block, LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
        TimetableItem item = new TimetableItem();
        item.setItemType("BLOCK");
        item.setSourceType("BLOCK");
        item.setTitle(block.getBlockName());
        item.setStartTime(block.getStartTime().isBefore(dayStart) ? dayStart : block.getStartTime());
        item.setEndTime(block.getEndTime().isAfter(dayEnd) ? dayEnd : block.getEndTime());
        item.setStatus("BLOCKED");
        item.setBlockId(block.getId());
        item.setBlockType(block.getBlockType());
        item.setBlockReason(block.getReason());
        return item;
    }

    private LocalDate normalizeWeekStart(LocalDate weekStart) {
        LocalDate base = weekStart == null ? LocalDate.now() : weekStart;
        return base.minusDays(base.getDayOfWeek().getValue() - 1L);
    }

    private String generatePlanCode() {
        LocalDateTime now = LocalDateTime.now();
        return "PL" + DATE_COMPACT.format(now) + TIME_COMPACT.format(now) + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    private String generateOccurrenceCode() {
        LocalDateTime now = LocalDateTime.now();
        return "OC" + DATE_COMPACT.format(now) + TIME_COMPACT.format(now) + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    private String generateBookingNo() {
        LocalDateTime now = LocalDateTime.now();
        return "BK" + DATE_COMPACT.format(now) + TIME_COMPACT.format(now) + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    private void validateClientRequestId(String clientRequestId) {
        if (trimToNull(clientRequestId) == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_PLAN_CLIENT_REQUEST_ID_REQUIRED, "clientRequestId不能为空");
        }
    }

    private void validateBookingClientRequestId(String clientRequestId) {
        if (trimToNull(clientRequestId) == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_ID_REQUIRED, "clientRequestId不能为空");
        }
    }

    private Set<Integer> normalizeDays(Collection<Integer> rawDays) {
        if (rawDays == null) {
            return Set.of();
        }
        Set<Integer> result = new HashSet<>();
        for (Integer day : rawDays) {
            if (day == null) {
                continue;
            }
            if (day < 1 || day > 7) {
                throw new BizException(HttpStatus.BAD_REQUEST,
                        ErrorCodes.ACTIVITY_PLAN_DAY_OF_WEEK_INVALID, "星期取值必须在1到7之间");
            }
            result.add(day);
        }
        return result;
    }

    private LocalTime parseClock(String value, String fieldName) {
        String clock = trimToNull(value);
        if (clock == null) {
            throw new BizException(fieldName + "不能为空");
        }
        return LocalTime.parse(clock);
    }

    private String resolveTitle(String title, String defaultTitle) {
        return trimToNull(title) == null ? defaultTitle : title.trim();
    }

    private Integer defaultIfNull(Integer value, Integer defaultValue) {
        return value == null ? defaultValue : value;
    }

    private <T> PageResponse<T> paginateList(List<T> records, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(size, 1);
        int from = Math.min((safePage - 1) * safeSize, records.size());
        int to = Math.min(from + safeSize, records.size());
        return PageResponse.<T>builder()
                .records(records.subList(from, to))
                .total(records.size())
                .page(safePage)
                .size(safeSize)
                .pageSize(safeSize)
                .build();
    }

    private boolean contains(String text, String keyword) {
        return text != null && keyword != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isOccurrenceBookable(ActivityOccurrence occurrence) {
        LocalDateTime now = LocalDateTime.now();
        if (!USER_VISIBLE_OCCURRENCE_STATUSES.contains(occurrence.getOccurrenceStatus())) {
            return false;
        }
        if (now.isBefore(occurrence.getBookingOpenTime()) || now.isAfter(occurrence.getBookingCloseTime())) {
            return false;
        }
        return occurrence.getCapacityBooked() < occurrence.getCapacityTotal();
    }

    private String conflictSlotKey(LocalDateTime startTime, LocalDateTime endTime) {
        return startTime + "_" + endTime;
    }

    private boolean acquireLock(String key, Duration ttl) {
        try {
            Boolean success = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
            return Boolean.TRUE.equals(success);
        } catch (RuntimeException ex) {
            ReentrantLock localLock = localLocks.computeIfAbsent(key, ignored -> new ReentrantLock());
            try {
                return localLock.tryLock(Math.max(ttl.getSeconds(), 1), TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    private void releaseLock(String key) {
        try {
            stringRedisTemplate.delete(key);
            return;
        } catch (RuntimeException ignored) {
        }
        ReentrantLock localLock = localLocks.get(key);
        if (localLock != null && localLock.isHeldByCurrentThread()) {
            localLock.unlock();
        }
    }

    private void refreshOccurrenceStock(ActivityOccurrence occurrence) {
        activityBookingStockService.refreshOccurrenceStock(occurrence);
    }

    private void invalidateWeekCache(LocalDate occurrenceDate, Long venueId) {
        LocalDate weekStart = normalizeWeekStart(occurrenceDate);
        List<String> keys = new ArrayList<>();
        keys.add("activity:timetable:week:admin:" + weekStart + ":all:false");
        keys.add("activity:timetable:week:admin:" + weekStart + ":all:true");
        keys.add("activity:timetable:week:admin:" + weekStart + ":" + venueId + ":false");
        keys.add("activity:timetable:week:admin:" + weekStart + ":" + venueId + ":true");
        try {
            stringRedisTemplate.delete(keys);
        } catch (RuntimeException ignored) {
        }
    }

    private void invalidateOccurrenceWeekCaches(LocalDate oldDate,
                                                Long oldVenueId,
                                                LocalDate newDate,
                                                Long newVenueId) {
        if (oldDate != null && oldVenueId != null) {
            invalidateWeekCache(oldDate, oldVenueId);
        }
        if (newDate != null && newVenueId != null
                && (!Objects.equals(oldDate, newDate) || !Objects.equals(oldVenueId, newVenueId))) {
            invalidateWeekCache(newDate, newVenueId);
        }
    }

    private <T> T getCache(String key, Class<T> clazz) {
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            return objectMapper.readValue(raw, clazz);
        } catch (RuntimeException | JsonProcessingException ex) {
            return null;
        }
    }

    private void putCache(String key, Object value, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (RuntimeException | JsonProcessingException ignored) {
        }
    }

    private void saveBookingLog(ActivityBooking booking,
                                String actionType,
                                String operatorType,
                                Long operatorId,
                                String operatorName,
                                String remark) {
        ActivityBookingLog log = new ActivityBookingLog();
        log.setBookingId(booking.getId());
        log.setOccurrenceId(booking.getOccurrenceId());
        log.setActionType(actionType);
        log.setOperatorType(operatorType);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setActionRemark(remark);
        activityBookingLogRepository.save(log);
    }

    private void saveStockLog(Long occurrenceId,
                              Long bookingId,
                              Long userId,
                              String operationType,
                              int quantity,
                              int beforeBooked,
                              int afterBooked,
                              String stockSource,
                              String clientRequestId,
                              String remark) {
        ActivityOccurrenceStockLog log = new ActivityOccurrenceStockLog();
        log.setOccurrenceId(occurrenceId);
        log.setBookingId(bookingId);
        log.setUserId(userId);
        log.setOperationType(operationType);
        log.setQuantity(quantity);
        log.setBeforeBooked(beforeBooked);
        log.setAfterBooked(afterBooked);
        log.setStockSource(stockSource);
        log.setClientRequestId(trimToNull(clientRequestId));
        log.setRemark(trimToNull(remark));
        activityOccurrenceStockLogRepository.save(log);
    }

    private Long currentOperatorId() {
        return SecurityUtils.currentUser() == null ? null : SecurityUtils.currentUser().getUserId();
    }

    private String currentOperatorName() {
        return SecurityUtils.currentUser() == null ? "UNKNOWN" : SecurityUtils.currentUser().getRealName();
    }

    @Data
    public static class TemplateCommand {
        private String templateCode;
        private String name;
        private String category;
        private String tags;
        private String description;
        private String notice;
        private Long bookingRuleId;
        private Integer defaultCapacity;
        private Integer defaultDurationMinutes;
        private Integer allowWaiting;
        private Integer allowUserTimeConflict;
        private Integer bookingOpenMinutesBefore;
        private Integer bookingCloseMinutesBefore;
        private Integer cancelDeadlineMinutesBefore;
        private Integer status;
    }

    @Data
    public static class OneOffPlanCommand {
        private Long templateId;
        private Long bookingRuleId;
        private String title;
        private Long venueId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer capacityTotal;
        private Integer allowWaiting;
        private Integer bookingOpenMinutesBefore;
        private Integer bookingCloseMinutesBefore;
        private Integer cancelDeadlineMinutesBefore;
        private String publishStatus;
        private String instructorName;
        private String organizerName;
        private String notice;
        private String remark;
        private String clientRequestId;
    }

    @Data
    public static class RecurringPlanCommand {
        private Long templateId;
        private Long bookingRuleId;
        private String title;
        private Long venueId;
        private Long timetableTemplateId;
        private Long timetableSlotId;
        private LocalDate startDate;
        private LocalDate endDate;
        private String startClock;
        private String endClock;
        private List<Integer> daysOfWeek;
        private Integer capacityTotal;
        private Integer allowWaiting;
        private Integer bookingOpenMinutesBefore;
        private Integer bookingCloseMinutesBefore;
        private Integer cancelDeadlineMinutesBefore;
        private String publishStatus;
        private String instructorName;
        private String organizerName;
        private String notice;
        private String remark;
        private Boolean skipConflicts;
        private String clientRequestId;
    }

    @Data
    public static class ConflictCheckCommand {
        private String mode;
        private Long templateId;
        private String title;
        private Long venueId;
        private Long timetableTemplateId;
        private Long timetableSlotId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private LocalDate startDate;
        private LocalDate endDate;
        private String startClock;
        private String endClock;
        private List<Integer> daysOfWeek;
        private String instructorName;
    }

    @Data
    public static class ConflictCheckResult {
        private int previewCount;
        private int conflictCount;
        private List<PreviewItem> previewItems = new ArrayList<>();
        private List<ConflictItem> conflicts = new ArrayList<>();
    }

    @Data
    public static class PreviewItem {
        private LocalDate date;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
    }

    @Data
    public static class ConflictItem {
        private String conflictType;
        private LocalDate date;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Long relatedOccurrenceId;
        private String relatedOccurrenceTitle;
        private String relatedVenueName;
        private String relatedInstructorName;
        private Long relatedBlockId;
        private String relatedBlockType;
        private String relatedBlockName;
        private String relatedReason;
        private String suggestion;
    }

    @Data
    public static class PlanCreateResult {
        private Long planId;
        private String planCode;
        private int generatedCount;
        private int skippedCount;
        private List<Long> occurrenceIds = new ArrayList<>();
    }

    @Data
    public static class PlanQuery {
        private String keyword;
        private String planType;
        private Long templateId;
        private Long venueId;
        private String planStatus;
        private String publishStatus;
        private LocalDate startDate;
        private LocalDate endDate;
        private int page = 1;
        private int size = 20;
    }

    @Data
    public static class PublishPlanCommand {
        private String publishStatus;
        private String remark;
        private String clientRequestId;
    }

    @Data
    public static class ChangePlanStatusCommand {
        private String planStatus;
        private String remark;
        private String clientRequestId;
    }

    @Data
    public static class CancelOccurrenceCommand {
        private String cancelReason;
        private Boolean notifyUsers;
        private String clientRequestId;
    }

    @Data
    public static class RescheduleOccurrenceCommand {
        private Long newVenueId;
        private LocalDateTime newStartTime;
        private LocalDateTime newEndTime;
        private String reason;
        private Boolean notifyUsers;
        private String clientRequestId;
    }

    @Data
    public static class ReplaceOccurrencePayload {
        private Long templateId;
        private String title;
        private Long venueId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer capacityTotal;
    }

    @Data
    public static class ReplaceOccurrenceCommand {
        private String replacementMode;
        private ReplaceOccurrencePayload newOccurrence;
        private String reason;
        private Boolean notifyUsers;
        private String clientRequestId;
    }

    @Data
    public static class PlanMutationResult {
        private Long planId;
        private String planCode;
        private String previousPublishStatus;
        private String previousPlanStatus;
        private String publishStatus;
        private String planStatus;
        private Integer affectedOccurrenceCount;
        private Boolean transitionApplied;
        private String remark;
    }

    @Data
    public static class OccurrenceCancelResult {
        private Long occurrenceId;
        private String occurrenceCode;
        private String previousOccurrenceStatus;
        private String occurrenceStatus;
        private Integer affectedBookingCount;
        private Boolean notified;
        private Boolean transitionApplied;
        private String cancelReason;
    }

    @Data
    public static class OccurrenceRescheduleResult {
        private Long oldOccurrenceId;
        private Long occurrenceId;
        private String occurrenceCode;
        private Long previousVenueId;
        private String previousVenueName;
        private LocalDateTime previousStartTime;
        private LocalDateTime previousEndTime;
        private Integer migratedBookingCount;
        private Long newVenueId;
        private String newVenueName;
        private LocalDateTime newStartTime;
        private LocalDateTime newEndTime;
        private Boolean notified;
        private Boolean transitionApplied;
        private String reason;
    }

    @Data
    public static class OccurrenceReplaceResult {
        private Long oldOccurrenceId;
        private String oldOccurrenceCode;
        private Long newOccurrenceId;
        private String newOccurrenceCode;
        private String oldOccurrenceStatus;
        private String newOccurrenceStatus;
        private Integer migratedBookingCount;
        private Boolean notified;
        private Boolean transitionApplied;
        private String reason;
    }

    @Data
    public static class PlanOccurrenceSummary {
        private Integer totalCount = 0;
        private Integer futureCount = 0;
        private Integer publishedCount = 0;
        private Integer fullCount = 0;
        private Integer lockedCount = 0;
        private Integer draftCount = 0;
        private Integer cancelledCount = 0;
        private Integer finishedCount = 0;
        private Integer bookedSeatCount = 0;
    }

    @Data
    public static class PlanRecurrenceItem {
        private Long recurrenceId;
        private String recurrenceType;
        private Integer dayOfWeek;
        private Integer intervalWeeks;
        private LocalDate recurrenceStartDate;
        private LocalDate recurrenceEndDate;
    }

    @Data
    public static class ActivityPlanSummary {
        private Long planId;
        private String planCode;
        private String planType;
        private Long templateId;
        private String templateCode;
        private String templateName;
        private String title;
        private String category;
        private Long timetableTemplateId;
        private String timetableTemplateName;
        private Long timetableSlotId;
        private String timetableSlotName;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String instructorName;
        private String organizerName;
        private Long bookingRuleId;
        private String bookingRuleName;
        private LocalDate startDate;
        private LocalDate endDate;
        private String startClock;
        private String endClock;
        private Integer capacityTotal;
        private String publishStatus;
        private String planStatus;
        private PlanOccurrenceSummary occurrenceSummary;
        private LocalDateTime nextOccurrenceStartTime;
        private LocalDateTime lastOccurrenceEndTime;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class ActivityPlanDetail extends ActivityPlanSummary {
        private Integer allowWaiting;
        private Integer allowCancel;
        private Integer realNameRequired;
        private String approvalMode;
        private Integer allowUserOverlapBooking;
        private Integer allowGroupBooking;
        private Integer maxGroupSize;
        private Integer bookingOpenMinutesBefore;
        private Integer bookingCloseMinutesBefore;
        private Integer cancelDeadlineMinutesBefore;
        private String notice;
        private String remark;
        private List<PlanRecurrenceItem> recurrences = new ArrayList<>();
    }

    @Data
    public static class WeeklyTimetableResponse {
        private LocalDate weekStart;
        private LocalDate weekEnd;
        private List<VenueWeekRow> venues = new ArrayList<>();
    }

    @Data
    public static class VenueWeekRow {
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private List<DayScheduleRow> days = new ArrayList<>();
    }

    @Data
    public static class DayScheduleRow {
        private LocalDate date;
        private List<TimetableItem> items = new ArrayList<>();
    }

    @Data
    public static class TimetableItem {
        private String itemType;
        private Long occurrenceId;
        private String planType;
        private String sourceType;
        private String title;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String status;
        private Integer capacityTotal;
        private Integer capacityBooked;
        private Integer waitingCount;
        private Long timetableTemplateId;
        private String timetableTemplateName;
        private Long timetableSlotId;
        private String timetableSlotName;
        private Long blockId;
        private String blockType;
        private String blockReason;
    }

    @Data
    public static class OccurrenceQuery {
        private Long planId;
        private Long templateId;
        private Long venueId;
        private String status;
        private LocalDate startDate;
        private LocalDate endDate;
        private String keyword;
        private int page = 1;
        private int size = 20;
    }

    @Data
    public static class ActivityOccurrenceSummary {
        private Long occurrenceId;
        private String occurrenceCode;
        private Long planId;
        private Long templateId;
        private String templateName;
        private String category;
        private String planType;
        private String sourceType;
        private Long timetableTemplateId;
        private String timetableTemplateName;
        private Long timetableSlotId;
        private String timetableSlotName;
        private String title;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String instructorName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer capacityTotal;
        private Integer capacityBooked;
        private Integer remainingCapacity;
        private String status;
    }

    @Data
    public static class ActivityOccurrenceDetail {
        private Long occurrenceId;
        private String occurrenceCode;
        private Long planId;
        private Long templateId;
        private String templateName;
        private String category;
        private String planType;
        private String sourceType;
        private Long timetableTemplateId;
        private String timetableTemplateName;
        private Long timetableSlotId;
        private String timetableSlotName;
        private Long bookingRuleId;
        private String bookingRuleName;
        private String title;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String instructorName;
        private String organizerName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer capacityTotal;
        private Integer capacityBooked;
        private Integer remainingCapacity;
        private Integer waitingCount;
        private Integer allowWaiting;
        private Integer allowCancel;
        private String approvalMode;
        private Integer allowUserOverlapBooking;
        private Integer allowGroupBooking;
        private Integer maxGroupSize;
        private String status;
        private boolean bookable;
        private boolean alreadyBooked;
        private LocalDateTime bookingOpenTime;
        private LocalDateTime bookingCloseTime;
        private LocalDateTime cancelDeadlineTime;
        private String notice;
        private List<BookingSummary> bookings = new ArrayList<>();
    }

    @Data
    public static class UserWeekResponse {
        private LocalDate weekStart;
        private LocalDate weekEnd;
        private List<UserDayScheduleRow> days = new ArrayList<>();
    }

    @Data
    public static class UserDayScheduleRow {
        private LocalDate date;
        private List<UserOccurrenceItem> items = new ArrayList<>();
    }

    @Data
    public static class UserOccurrenceItem {
        private Long occurrenceId;
        private Long templateId;
        private String templateName;
        private String category;
        private String title;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String instructorName;
        private Integer capacityTotal;
        private Integer capacityBooked;
        private Integer remainingCapacity;
        private String status;
        private Integer allowWaiting;
        private boolean bookable;
        private boolean alreadyBooked;
    }

    @Data
    public static class UserOccurrenceQuery {
        private Long venueId;
        private Long templateId;
        private String category;
        private String keyword;
        private LocalDate startDate;
        private LocalDate endDate;
        private boolean onlyBookable;
        private int page = 1;
        private int size = 10;
    }

    @Data
    public static class CoursePlanQuery {
        private Long venueId;
        private String category;
        private String keyword;
        private int page = 1;
        private int size = 10;
    }

    @Data
    public static class CoursePlanSummary {
        private Long planId;
        private String planCode;
        private String title;
        private String category;
        private Long templateId;
        private String templateName;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private String instructorName;
        private String organizerName;
        private LocalDate startDate;
        private LocalDate endDate;
        private String startClock;
        private String endClock;
        private Integer capacityTotal;
        private Integer sessionCount;
        private Double totalHours;
        private Integer remainingCapacity;
        private String status;
        private boolean canEnroll;
        private boolean enrolled;
        private LocalDateTime firstStartTime;
        private LocalDateTime lastEndTime;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class CoursePlanDetail extends CoursePlanSummary {
        private String notice;
        private List<UserOccurrenceItem> occurrences = new ArrayList<>();
    }

    @Data
    public static class CourseEnrollmentCommand {
        private Long planId;
        private String clientRequestId;
    }

    @Data
    public static class CourseEnrollmentResult {
        private Long planId;
        private String title;
        private String bookingStatus;
        private Integer bookedOccurrenceCount;
        private List<Long> bookingIds = new ArrayList<>();
        private LocalDateTime firstStartTime;
        private LocalDateTime lastEndTime;
    }

    @Data
    public static class CourseEnrollmentQuery {
        private String keyword;
        private int page = 1;
        private int size = 10;
    }

    @Data
    public static class CourseEnrollmentSummary {
        private Long planId;
        private String title;
        private String category;
        private String venueName;
        private String instructorName;
        private String bookingStatus;
        private Integer bookedOccurrenceCount;
        private List<Long> bookingIds = new ArrayList<>();
        private LocalDateTime enrolledAt;
        private LocalDateTime firstStartTime;
        private LocalDateTime lastEndTime;
    }

    @Data
    public static class CreateBookingCommand {
        private Long occurrenceId;
        private Integer seatCount;
        private String clientRequestId;
    }

    @Data
    public static class CancelBookingCommand {
        private String reason;
        private String clientRequestId;
    }

    @Data
    public static class BookingResult {
        private Long bookingId;
        private String bookingNo;
        private String bookingStatus;
        private Long occurrenceId;
        private Integer remainingCapacity;
    }

    @Data
    public static class BookingSummary {
        private Long bookingId;
        private String bookingNo;
        private Long occurrenceId;
        private String occurrenceTitle;
        private String venueName;
        private Long userId;
        private String userName;
        private String userMobile;
        private Integer seatCount;
        private String bookingStatus;
        private LocalDateTime occurrenceStartTime;
        private LocalDateTime occurrenceEndTime;
        private LocalDateTime bookedAt;
        private LocalDateTime cancelledAt;
        private String cancelReason;
        private LocalDateTime checkInAt;
        private String checkInMethod;
        private String reminderStatus;
        private String reminderStatusText;
        private String reminderAuthStatus;
        private boolean reminderEnabled;
        private LocalDateTime reminderNotifiedAt;
    }

    @Data
    public static class BookingDetail {
        private Long bookingId;
        private String bookingNo;
        private Long occurrenceId;
        private String occurrenceTitle;
        private Long venueId;
        private String venueName;
        private String buildingName;
        private String roomNo;
        private Long userId;
        private String userName;
        private String userMobile;
        private Integer seatCount;
        private String bookingStatus;
        private String occurrenceStatus;
        private LocalDateTime occurrenceStartTime;
        private LocalDateTime occurrenceEndTime;
        private LocalDateTime bookingOpenTime;
        private LocalDateTime bookingCloseTime;
        private LocalDateTime cancelDeadlineTime;
        private Integer allowCancel;
        private boolean canCancel;
        private boolean bookingCodeAvailable;
        private LocalDateTime bookedAt;
        private LocalDateTime cancelledAt;
        private String cancelReason;
        private LocalDateTime checkInAt;
        private String checkInMethod;
        private String notice;
        private String reminderStatus;
        private String reminderStatusText;
        private String reminderAuthStatus;
        private boolean reminderEnabled;
        private LocalDateTime reminderNotifiedAt;
    }

    private record ReminderStatusView(String status,
                                      String statusText,
                                      String authStatus,
                                      boolean enabled,
                                      LocalDateTime notifiedAt) {
    }

    @Data
    public static class BookingQuery {
        private String bookingStatus;
        private String keyword;
        private LocalDate startDate;
        private LocalDate endDate;
        private int page = 1;
        private int size = 20;
    }

    @Data
    private static class CandidateSlot {
        private final String title;
        private final LocalDate occurrenceDate;
        private final LocalDateTime startTime;
        private final LocalDateTime endTime;
        private Long venueId;

        private CandidateSlot(String title, LocalDate occurrenceDate, LocalDateTime startTime, LocalDateTime endTime, Long venueId) {
            this.title = title;
            this.occurrenceDate = occurrenceDate;
            this.startTime = startTime;
            this.endTime = endTime;
            this.venueId = venueId;
        }
    }
}
