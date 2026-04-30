package com.olderadmin.repository;

import com.olderadmin.model.ActivityPlanRecurrence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityPlanRecurrenceRepository extends JpaRepository<ActivityPlanRecurrence, Long> {
    List<ActivityPlanRecurrence> findByPlanIdOrderByDayOfWeekAsc(Long planId);
}
