package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "activity_booking", indexes = {
        @Index(name = "idx_activity_booking_occurrence", columnList = "occurrenceId,bookingStatus,bookedAt"),
        @Index(name = "idx_activity_booking_user", columnList = "userId,bookingStatus,bookedAt"),
        @Index(name = "idx_activity_booking_user_time", columnList = "userId,occurrenceStartTime,occurrenceEndTime"),
        @Index(name = "idx_activity_booking_active", columnList = "occurrenceId,userId,activeBookingFlag")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_activity_booking_no", columnNames = "bookingNo"),
        @UniqueConstraint(name = "uk_activity_booking_user_request", columnNames = {"userId", "clientRequestId"}),
        @UniqueConstraint(name = "uk_activity_booking_active", columnNames = {"occurrenceId", "userId", "activeBookingFlag"})
})
public class ActivityBooking extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String bookingNo;

    @Column(nullable = false)
    private Long occurrenceId;

    @Column
    private Long planId;

    @Column
    private Long templateId;

    @Column
    private Long venueId;

    @Column(nullable = false)
    private Long userId;

    @Column(length = 64)
    private String userName;

    @Column(length = 20)
    private String userMobile;

    @Column(nullable = false, length = 120)
    private String occurrenceTitle;

    @Column(length = 100)
    private String venueName;

    @Column(nullable = false)
    private LocalDateTime occurrenceStartTime;

    @Column(nullable = false)
    private LocalDateTime occurrenceEndTime;

    @Column(nullable = false)
    private Integer seatCount = 1;

    @Column(nullable = false, length = 20)
    private String bookingStatus = "BOOKED";

    @Column
    private Integer activeBookingFlag = 1;

    @Column(nullable = false, length = 20)
    private String bookingSource = "WECHAT";

    @Column(length = 80)
    private String clientRequestId;

    @Column(nullable = false)
    private LocalDateTime bookedAt;

    @Column
    private LocalDateTime cancelledAt;

    @Column(length = 300)
    private String cancelReason;

    @Column
    private LocalDateTime checkInAt;

    @Column(length = 20)
    private String checkInMethod;

    @Column
    private Long checkInOperatorId;

    @Column(length = 64)
    private String checkInOperatorName;

    @Column(length = 64)
    private String checkInDeviceId;

    @Column(length = 64)
    private String checkInGateCode;

    @Column(length = 300)
    private String checkInRemark;
}
