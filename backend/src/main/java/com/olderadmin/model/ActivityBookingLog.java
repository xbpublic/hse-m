package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "activity_booking_log", indexes = {
        @Index(name = "idx_activity_booking_log_booking", columnList = "bookingId"),
        @Index(name = "idx_activity_booking_log_occurrence", columnList = "occurrenceId")
})
public class ActivityBookingLog extends BaseEntity {

    @Column(nullable = false)
    private Long bookingId;

    @Column(nullable = false)
    private Long occurrenceId;

    @Column(nullable = false, length = 32)
    private String actionType;

    @Column(nullable = false, length = 20)
    private String operatorType;

    @Column
    private Long operatorId;

    @Column(length = 64)
    private String operatorName;

    @Column(length = 300)
    private String actionRemark;
}
