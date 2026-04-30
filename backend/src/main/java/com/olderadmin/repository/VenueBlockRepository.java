package com.olderadmin.repository;

import com.olderadmin.model.VenueBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VenueBlockRepository extends JpaRepository<VenueBlock, Long> {

    Optional<VenueBlock> findByVenueIdAndClientRequestId(Long venueId, String clientRequestId);

    Optional<VenueBlock> findByVenueIdAndBlockTypeAndBlockNameAndStartTimeAndEndTimeAndStatus(
            Long venueId,
            String blockType,
            String blockName,
            LocalDateTime startTime,
            LocalDateTime endTime,
            Integer status
    );

    List<VenueBlock> findByVenueIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThan(
            Long venueId,
            Integer status,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    List<VenueBlock> findByStatusAndStartTimeLessThanAndEndTimeGreaterThan(
            Integer status,
            LocalDateTime endTime,
            LocalDateTime startTime
    );

    List<VenueBlock> findByVenueIdOrderByStartTimeDesc(Long venueId);
}
