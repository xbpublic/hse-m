package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "activity_occurrence", indexes = {
        @Index(name = "idx_occurrence_plan", columnList = "planId"),
        @Index(name = "idx_occurrence_template", columnList = "templateId"),
        @Index(name = "idx_occurrence_booking_rule", columnList = "bookingRuleId"),
        @Index(name = "idx_occurrence_category_date", columnList = "category,occurrenceDate"),
        @Index(name = "idx_occurrence_date_status", columnList = "occurrenceDate,occurrenceStatus"),
        @Index(name = "idx_occurrence_venue_time", columnList = "venueId,startTime,endTime"),
        @Index(name = "idx_occurrence_instructor_time", columnList = "instructorName,startTime,endTime")
})
public class ActivityOccurrence extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String occurrenceCode;

    @Column(nullable = false)
    private Long planId;

    @Column(nullable = false)
    private Long templateId;

    @Column(length = 40)
    private String templateCode;

    @Column(length = 100)
    private String templateName;

    @Column(length = 64)
    private String category;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false)
    private LocalDate occurrenceDate;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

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
    private Integer capacityTotal = 30;

    @Column(nullable = false)
    private Integer capacityBooked = 0;

    @Column(nullable = false)
    private Integer waitingCount = 0;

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
    private LocalDateTime bookingOpenTime;

    @Column(nullable = false)
    private LocalDateTime bookingCloseTime;

    @Column(nullable = false)
    private LocalDateTime cancelDeadlineTime;

    @Column(nullable = false, length = 20)
    private String occurrenceStatus = "PUBLISHED";

    @Column(nullable = false, length = 20)
    private String sourceType = "PLAN";

    @Column(nullable = false, length = 20)
    private String planType = "ONE_OFF";

    @Column(length = 500)
    private String notice;

    @Column(length = 500)
    private String cancelReason;

    @Column
    private Long replacementOfOccurrenceId;

    @Version
    @Column(nullable = false)
    private Integer versionNo = 0;
}
