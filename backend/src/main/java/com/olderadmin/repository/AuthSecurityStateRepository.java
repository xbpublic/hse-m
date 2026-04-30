package com.olderadmin.repository;

import com.olderadmin.model.AuthSecurityState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AuthSecurityStateRepository extends JpaRepository<AuthSecurityState, Long> {
    Optional<AuthSecurityState> findByUserId(Long userId);
}
