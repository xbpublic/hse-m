package com.olderadmin.repository;

import com.olderadmin.model.AuthPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AuthPolicyRepository extends JpaRepository<AuthPolicy, Long> {
    Optional<AuthPolicy> findByScopeTypeAndScopeValue(String scopeType, String scopeValue);
}
