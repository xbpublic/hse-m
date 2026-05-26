package com.olderadmin.repository;

import com.olderadmin.model.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    long countByStatus(String status);

    long countByStartTimeBetween(LocalDateTime start, LocalDateTime end);

    List<Reservation> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);

    List<Reservation> findByVenueIdAndStartTimeBetweenOrderByStartTimeAsc(Long venueId, LocalDateTime start, LocalDateTime end);

    List<Reservation> findByStartTimeBetweenOrderByStartTimeAsc(LocalDateTime start, LocalDateTime end);

    List<Reservation> findByVenueIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThan(Long venueId,
                                                                                       String status,
                                                                                       LocalDateTime endTime,
                                                                                       LocalDateTime startTime);

    List<Reservation> findByVenueIdAndStartTimeLessThanAndEndTimeGreaterThan(Long venueId,
                                                                              LocalDateTime endTime,
                                                                              LocalDateTime startTime);

    List<Reservation> findByVenueIdAndActivityNameAndStartTimeAndEndTime(Long venueId,
                                                                          String activityName,
                                                                          LocalDateTime startTime,
                                                                          LocalDateTime endTime);

    List<Reservation> findByUserIdOrderByCreatedAtDesc(Long userId);
}
