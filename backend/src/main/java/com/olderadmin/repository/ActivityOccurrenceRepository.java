package com.olderadmin.repository;

import com.olderadmin.model.ActivityOccurrence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface ActivityOccurrenceRepository extends JpaRepository<ActivityOccurrence, Long>, JpaSpecificationExecutor<ActivityOccurrence> {
    Optional<ActivityOccurrence> findByOccurrenceCode(String occurrenceCode);

    boolean existsByVenueId(Long venueId);

    boolean existsByTemplateId(Long templateId);

    boolean existsByBookingRuleId(Long bookingRuleId);

    List<ActivityOccurrence> findByVenueId(Long venueId);

    List<ActivityOccurrence> findByPlanIdOrderByStartTimeAsc(Long planId);

    List<ActivityOccurrence> findByPlanIdIn(Collection<Long> planIds);

    List<ActivityOccurrence> findByOccurrenceDateBetweenOrderByVenueIdAscStartTimeAsc(LocalDate startDate, LocalDate endDate);

    long countByOccurrenceDateBetween(LocalDate startDate, LocalDate endDate);

    long countByOccurrenceDateBetweenAndOccurrenceStatusIn(LocalDate startDate,
                                                           LocalDate endDate,
                                                           Collection<String> occurrenceStatuses);

    List<ActivityOccurrence> findByOccurrenceDateBetweenOrderByIdAsc(LocalDate startDate, LocalDate endDate, Pageable pageable);

    List<ActivityOccurrence> findByOccurrenceDateBetweenAndVenueIdOrderByStartTimeAsc(LocalDate startDate, LocalDate endDate, Long venueId);

    List<ActivityOccurrence> findByVenueIdAndOccurrenceStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
            Long venueId,
            Collection<String> occurrenceStatuses,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    List<ActivityOccurrence> findByInstructorNameAndOccurrenceStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
            String instructorName,
            Collection<String> occurrenceStatuses,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ActivityOccurrence> findWithLockById(Long id);
}
