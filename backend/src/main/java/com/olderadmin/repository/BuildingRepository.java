package com.olderadmin.repository;

import com.olderadmin.model.Building;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BuildingRepository extends JpaRepository<Building, Long> {
    Optional<Building> findByBuildingCode(String buildingCode);
}
