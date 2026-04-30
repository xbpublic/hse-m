package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "reservation")
public class Reservation extends BaseEntity {
    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long venueId;

    @Column(nullable = false, length = 100)
    private String activityName;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(nullable = false)
    private Integer participants = 1;

    @Column(length = 300)
    private String purpose;

    @Column(length = 300)
    private String rejectReason;

    @Transient
    private String userName;

    @Transient
    private String userPhone;

    @Transient
    private String venueName;

    @Transient
    private String venueLocation;

    @Transient
    private Integer venueCapacity;

    @Transient
    private Integer reservedParticipants;

    @Transient
    private Integer approvedParticipants;

    @Transient
    private Integer pendingParticipants;

    @Transient
    private Integer remainingCapacity;

    @Transient
    private Integer approvableCapacity;

    @Transient
    private LocalDateTime submitTime;
}
