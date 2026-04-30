package com.olderadmin.repository;

import com.olderadmin.model.VenueEquipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VenueEquipmentRepository extends JpaRepository<VenueEquipment, Long> {
    List<VenueEquipment> findByVenueIdOrderByIdAsc(Long venueId);

    boolean existsByEquipmentId(Long equipmentId);

    void deleteByVenueId(Long venueId);
}
