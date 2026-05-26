package com.olderadmin.repository;

import com.olderadmin.model.ActivityTimetableSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ActivityTimetableSlotRepository extends JpaRepository<ActivityTimetableSlot, Long> {

    List<ActivityTimetableSlot> findByTemplateIdOrderBySortOrderAscIdAsc(Long templateId);

    List<ActivityTimetableSlot> findByTemplateIdInOrderByTemplateIdAscSortOrderAscIdAsc(Collection<Long> templateIds);

    void deleteByTemplateId(Long templateId);
}
