package com.olderadmin.repository;

import com.olderadmin.model.SmsCodeLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface SmsCodeLogRepository extends JpaRepository<SmsCodeLog, Long> {
    long countByMobileAndSceneAndCreatedAtAfter(String mobile, String scene, LocalDateTime createdAt);

    Optional<SmsCodeLog> findTopByMobileAndSceneAndUsedFlagOrderByIdDesc(String mobile, String scene, Integer usedFlag);
}
