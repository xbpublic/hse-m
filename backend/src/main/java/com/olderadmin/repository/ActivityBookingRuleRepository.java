package com.olderadmin.repository;

import com.olderadmin.model.ActivityBookingRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ActivityBookingRuleRepository extends JpaRepository<ActivityBookingRule, Long> {
    Optional<ActivityBookingRule> findByRuleName(String ruleName);
}
