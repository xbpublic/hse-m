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
@Table(name = "activity_timetable_template", indexes = {
        @Index(name = "idx_activity_timetable_template_code", columnList = "templateCode"),
        @Index(name = "idx_activity_timetable_template_status", columnList = "status")
})
public class ActivityTimetableTemplate extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String templateCode;

    @Column(nullable = false, length = 100)
    private String templateName;

    @Column(length = 20)
    private String status = "ENABLED";

    @Column(length = 500)
    private String description;
}
