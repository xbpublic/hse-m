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
@Table(name = "activity_booking_rule", indexes = {
        @Index(name = "idx_activity_booking_rule_status", columnList = "status"),
        @Index(name = "idx_activity_booking_rule_approval_mode", columnList = "approvalMode")
})
public class ActivityBookingRule extends BaseEntity {

    @Column(nullable = false, unique = true, length = 80)
    private String ruleName;

    @Column(nullable = false)
    private Integer advanceBookingDays = 7;

    @Column(nullable = false)
    private Integer maxBookingPerUserPerDay = 2;

    @Column(nullable = false)
    private Integer maxBookingPerUserPerWeek = 5;

    @Column(nullable = false)
    private Integer allowWaiting = 1;

    @Column(nullable = false)
    private Integer allowCancel = 1;

    @Column(nullable = false)
    private Integer cancelDeadlineMinutes = 120;

    @Column(nullable = false)
    private Integer realNameRequired = 1;

    @Column(nullable = false, length = 20)
    private String approvalMode = "AUTO";

    @Column(nullable = false)
    private Integer allowUserOverlapBooking = 0;

    @Column(nullable = false)
    private Integer allowGroupBooking = 0;

    @Column(nullable = false)
    private Integer maxGroupSize = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String description;
}
