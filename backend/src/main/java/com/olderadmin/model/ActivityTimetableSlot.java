package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@Entity
@Table(name = "activity_timetable_slot", indexes = {
        @Index(name = "idx_activity_timetable_slot_template", columnList = "templateId,sortOrder"),
        @Index(name = "idx_activity_timetable_slot_status", columnList = "status")
})
public class ActivityTimetableSlot extends BaseEntity {

    @Column(nullable = false)
    private Long templateId;

    @Column(nullable = false, length = 40)
    private String periodName;

    @Column(nullable = false, length = 80)
    private String slotName;

    @Column(nullable = false)
    private LocalTime startClock;

    @Column(nullable = false)
    private LocalTime endClock;

    @Column(nullable = false)
    private Integer sortOrder = 0;

    @Column(length = 20)
    private String status = "ENABLED";
}
