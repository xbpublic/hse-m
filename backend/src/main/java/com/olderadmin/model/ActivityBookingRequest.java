package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "activity_booking_request", indexes = {
        @Index(name = "idx_activity_booking_request_booking", columnList = "bookingId"),
        @Index(name = "idx_activity_booking_request_occurrence", columnList = "occurrenceId"),
        @Index(name = "idx_activity_booking_request_status", columnList = "requestStatus,updatedAt")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_activity_booking_request_user", columnNames = {"userId", "requestType", "clientRequestId"})
})
public class ActivityBookingRequest extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String requestType;

    @Column(nullable = false, length = 80)
    private String clientRequestId;

    @Column(nullable = false)
    private Long occurrenceId;

    @Column
    private Long bookingId;

    @Column(nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false, length = 20)
    private String requestStatus;

    @Lob
    @Column(columnDefinition = "text")
    private String responseBody;

    @Column(length = 64)
    private String failureCode;

    @Column(length = 500)
    private String failureMessage;

    @Column
    private LocalDateTime processedAt;
}
