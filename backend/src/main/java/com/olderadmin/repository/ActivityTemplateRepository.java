package com.olderadmin.repository;

import com.olderadmin.model.ActivityTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ActivityTemplateRepository extends JpaRepository<ActivityTemplate, Long>, JpaSpecificationExecutor<ActivityTemplate> {
    Optional<ActivityTemplate> findByTemplateCode(String templateCode);

    boolean existsByBookingRuleId(Long bookingRuleId);
}
