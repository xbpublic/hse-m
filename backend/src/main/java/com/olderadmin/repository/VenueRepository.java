package com.olderadmin.repository;

import com.olderadmin.model.Venue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VenueRepository extends JpaRepository<Venue, Long> {
    Optional<Venue> findByRoomCode(String roomCode);

    long countByBuildingId(Long buildingId);

    List<Venue> findByBuildingId(Long buildingId);
}
