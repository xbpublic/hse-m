package com.olderadmin.repository;

import com.olderadmin.model.EquipmentCatalog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EquipmentCatalogRepository extends JpaRepository<EquipmentCatalog, Long> {
    Optional<EquipmentCatalog> findByEquipmentCode(String equipmentCode);
}
