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
@Table(name = "activity_plan_recurrence", indexes = {
        @Index(name = "idx_activity_plan_recurrence_plan", columnList = "planId"),
        @Index(name = "idx_activity_plan_recurrence_day", columnList = "dayOfWeek")
})
public class ActivityPlanRecurrence extends BaseEntity {

    @Column(nullable = false)
    private Long planId;

    @Column(nullable = false, length = 20)
    private String recurrenceType = "WEEKLY";

    @Column(nullable = false)
    private Integer dayOfWeek;

    @Column(nullable = false)
    private Integer intervalWeeks = 1;

    @Column(nullable = false)
    private LocalDate recurrenceStartDate;

    @Column(nullable = false)
    private LocalDate recurrenceEndDate;
}
