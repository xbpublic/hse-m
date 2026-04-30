package com.olderadmin.repository;

import com.olderadmin.model.ActivityPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ActivityPlanRepository extends JpaRepository<ActivityPlan, Long>, JpaSpecificationExecutor<ActivityPlan> {
    Optional<ActivityPlan> findByPlanCode(String planCode);

    boolean existsByVenueId(Long venueId);

    boolean existsByTemplateId(Long templateId);

    boolean existsByBookingRuleId(Long bookingRuleId);
}
