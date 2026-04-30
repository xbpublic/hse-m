package com.olderadmin.repository;

import com.olderadmin.model.DataDictionary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataDictionaryRepository extends JpaRepository<DataDictionary, Long> {
    Page<DataDictionary> findByTypeCodeContainingIgnoreCase(String typeCode, Pageable pageable);

    List<DataDictionary> findByTypeCodeOrderBySortNoAscIdDesc(String typeCode);
}
