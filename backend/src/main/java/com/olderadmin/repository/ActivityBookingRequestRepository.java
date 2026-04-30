package com.olderadmin.repository;

import com.olderadmin.model.ActivityBookingRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ActivityBookingRequestRepository extends JpaRepository<ActivityBookingRequest, Long> {
    Optional<ActivityBookingRequest> findByUserIdAndRequestTypeAndClientRequestId(Long userId, String requestType, String clientRequestId);
}
