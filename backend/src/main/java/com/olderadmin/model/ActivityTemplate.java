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
@Table(name = "activity_template", indexes = {
        @Index(name = "idx_activity_template_status", columnList = "status"),
        @Index(name = "idx_activity_template_category", columnList = "category"),
        @Index(name = "idx_activity_template_booking_rule", columnList = "bookingRuleId")
})
public class ActivityTemplate extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String templateCode;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 40)
    private String category;

    @Column(length = 100)
    private String tags;

    @Column(length = 500)
    private String description;

    @Column(length = 500)
    private String notice;

    @Column
    private Long bookingRuleId;

    @Column(length = 80)
    private String bookingRuleName;

    @Column(nullable = false)
    private Integer defaultCapacity = 30;

    @Column(nullable = false)
    private Integer defaultDurationMinutes = 120;

    @Column(nullable = false)
    private Integer allowWaiting = 0;

    @Column(nullable = false)
    private Integer allowUserTimeConflict = 0;

    @Column(nullable = false)
    private Integer bookingOpenMinutesBefore = 10080;

    @Column(nullable = false)
    private Integer bookingCloseMinutesBefore = 30;

    @Column(nullable = false)
    private Integer cancelDeadlineMinutesBefore = 60;

    @Column(nullable = false)
    private Integer status = 1;
}
