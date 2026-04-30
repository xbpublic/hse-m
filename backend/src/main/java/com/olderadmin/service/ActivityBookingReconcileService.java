package com.olderadmin.service;

import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityBookingReconcileService {

    private static final List<String> ACTIVE_BOOKING_STATUSES = List.of("BOOKED");
    private static final int BATCH_SIZE = 200;

    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final ActivityBookingRepository activityBookingRepository;
    private final ActivityBookingStockService activityBookingStockService;

    @Scheduled(cron = "0 */10 * * * ?")
    @Transactional
    public void reconcileRecentOccurrenceStocks() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(7);
        LocalDate endDate = today.plusDays(30);
        int page = 0;
        while (true) {
            Pageable pageable = PageRequest.of(page, BATCH_SIZE, Sort.by(Sort.Direction.ASC, "id"));
            List<ActivityOccurrence> occurrences = activityOccurrenceRepository
                    .findByOccurrenceDateBetweenOrderByIdAsc(startDate, endDate, pageable);
            if (occurrences.isEmpty()) {
                return;
            }
            for (ActivityOccurrence occurrence : occurrences) {
                reconcileSingleOccurrence(occurrence);
            }
            if (occurrences.size() < BATCH_SIZE) {
                return;
            }
            page++;
        }
    }

    @Transactional
    public void reconcileSingleOccurrence(Long occurrenceId) {
        activityOccurrenceRepository.findById(occurrenceId)
                .ifPresent(this::reconcileSingleOccurrence);
    }

    private void reconcileSingleOccurrence(ActivityOccurrence occurrence) {
        if (occurrence.getEndTime() != null && occurrence.getEndTime().isBefore(LocalDateTime.now().minusDays(3))) {
            return;
        }
        int actualBooked = activityBookingRepository.countSeatCountByOccurrenceIdAndBookingStatusIn(occurrence.getId(), ACTIVE_BOOKING_STATUSES);
        int normalizedBooked = Math.max(actualBooked, 0);
        boolean changed = normalizedBooked != occurrence.getCapacityBooked();
        if (changed) {
            int before = occurrence.getCapacityBooked();
            occurrence.setCapacityBooked(normalizedBooked);
            if ("FULL".equals(occurrence.getOccurrenceStatus()) && normalizedBooked < occurrence.getCapacityTotal()) {
                occurrence.setOccurrenceStatus("PUBLISHED");
            } else if ("PUBLISHED".equals(occurrence.getOccurrenceStatus()) && normalizedBooked >= occurrence.getCapacityTotal()) {
                occurrence.setOccurrenceStatus("FULL");
            }
            activityOccurrenceRepository.save(occurrence);
            log.warn("reconcile activity occurrence stock: occurrenceId={}, beforeBooked={}, afterBooked={}, status={}",
                    occurrence.getId(), before, normalizedBooked, occurrence.getOccurrenceStatus());
        }
        activityBookingStockService.refreshOccurrenceStock(occurrence);
    }
}
