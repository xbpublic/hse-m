package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "activity_plan", indexes = {
        @Index(name = "idx_activity_plan_template", columnList = "templateId"),
        @Index(name = "idx_activity_plan_venue", columnList = "venueId"),
        @Index(name = "idx_activity_plan_publish_status", columnList = "publishStatus"),
        @Index(name = "idx_activity_plan_plan_status", columnList = "planStatus"),
        @Index(name = "idx_activity_plan_booking_rule", columnList = "bookingRuleId")
})
public class ActivityPlan extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String planCode;

    @Column(nullable = false, length = 20)
    private String planType;

    @Column(nullable = false)
    private Long templateId;

    @Column(length = 40)
    private String templateCode;

    @Column(length = 100)
    private String templateName;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 64)
    private String category;

    @Column(nullable = false)
    private Long venueId;

    @Column(length = 100)
    private String venueName;

    @Column(length = 100)
    private String buildingName;

    @Column(length = 40)
    private String roomNo;

    @Column(length = 64)
    private String instructorName;

    @Column(length = 64)
    private String organizerName;

    @Column
    private Long bookingRuleId;

    @Column(length = 80)
    private String bookingRuleName;

    @Column
    private Long timetableTemplateId;

    @Column(length = 40)
    private String timetableTemplateCode;

    @Column(length = 100)
    private String timetableTemplateName;

    @Column
    private Long timetableSlotId;

    @Column(length = 40)
    private String timetableSlotPeriod;

    @Column(length = 80)
    private String timetableSlotName;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, length = 8)
    private String startClock;

    @Column(nullable = false, length = 8)
    private String endClock;

    @Column(nullable = false)
    private Integer capacityTotal = 30;

    @Column(nullable = false)
    private Integer allowWaiting = 0;

    @Column(nullable = false)
    private Integer allowCancel = 1;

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
    private Integer bookingOpenMinutesBefore = 10080;

    @Column(nullable = false)
    private Integer bookingCloseMinutesBefore = 30;

    @Column(nullable = false)
    private Integer cancelDeadlineMinutesBefore = 60;

    @Column(length = 20)
    private String publishStatus = "PUBLISHED";

    @Column(length = 20)
    private String planStatus = "ACTIVE";

    @Column(name = "status", length = 20)
    private String legacyStatus;

    @Column(length = 500)
    private String notice;

    @Column(length = 500)
    private String remark;
}
