package com.olderadmin.repository;

import com.olderadmin.model.ApiIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiIdempotencyRecordRepository extends JpaRepository<ApiIdempotencyRecord, Long> {

    Optional<ApiIdempotencyRecord> findByOperatorIdAndEndpointKeyAndRequestKey(Long operatorId, String endpointKey, String requestKey);
}
