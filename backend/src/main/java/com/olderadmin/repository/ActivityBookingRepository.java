package com.olderadmin.repository;

import com.olderadmin.model.ActivityBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ActivityBookingRepository extends JpaRepository<ActivityBooking, Long>, JpaSpecificationExecutor<ActivityBooking> {
    List<ActivityBooking> findByOccurrenceIdAndBookingStatusInOrderByBookedAtAsc(Long occurrenceId, Collection<String> statuses);

    boolean existsByOccurrenceIdIn(Collection<Long> occurrenceIds);

    List<ActivityBooking> findByUserIdOrderByBookedAtDesc(Long userId);

    List<ActivityBooking> findByUserIdAndBookingStatusInOrderByBookedAtDesc(Long userId, Collection<String> statuses);

    List<ActivityBooking> findByUserIdAndBookingStatusInOrderByOccurrenceStartTimeAsc(Long userId,
                                                                                       Collection<String> statuses);

    List<ActivityBooking> findByBookingStatusInAndOccurrenceStartTimeGreaterThanEqualAndOccurrenceStartTimeLessThanOrderByUserIdAscOccurrenceStartTimeAsc(
            Collection<String> statuses,
            LocalDateTime startTime,
            LocalDateTime endTime
    );

    List<ActivityBooking> findByUserIdAndOccurrenceIdInAndBookingStatusIn(Long userId,
                                                                          Collection<Long> occurrenceIds,
                                                                          Collection<String> statuses);

    boolean existsByOccurrenceIdAndUserIdAndBookingStatusIn(Long occurrenceId, Long userId, Collection<String> statuses);

    List<ActivityBooking> findByUserIdAndBookingStatusInAndOccurrenceStartTimeLessThanAndOccurrenceEndTimeGreaterThan(
            Long userId,
            Collection<String> statuses,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    Optional<ActivityBooking> findByUserIdAndClientRequestId(Long userId, String clientRequestId);

    Optional<ActivityBooking> findByIdAndUserId(Long id, Long userId);

    Optional<ActivityBooking> findByOccurrenceIdAndUserIdAndActiveBookingFlag(Long occurrenceId, Long userId, Integer activeBookingFlag);

    boolean existsByUserIdAndBookingStatusInAndOccurrenceStartTimeLessThanAndOccurrenceEndTimeGreaterThan(
            Long userId,
            Collection<String> statuses,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    @Query("select coalesce(sum(b.seatCount), 0) from ActivityBooking b where b.occurrenceId = :occurrenceId and b.bookingStatus in :statuses")
    int countSeatCountByOccurrenceIdAndBookingStatusIn(@Param("occurrenceId") Long occurrenceId,
                                                       @Param("statuses") Collection<String> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ActivityBooking> findWithLockById(Long id);
}
