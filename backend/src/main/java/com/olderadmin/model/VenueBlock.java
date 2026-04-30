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
@Table(name = "venue_block", indexes = {
        @Index(name = "idx_venue_block_venue_time", columnList = "venueId,startTime,endTime,status"),
        @Index(name = "idx_venue_block_request", columnList = "venueId,clientRequestId")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_venue_block_request", columnNames = {"venueId", "clientRequestId"})
})
public class VenueBlock extends BaseEntity {

    @Column(nullable = false)
    private Long venueId;

    @Column(length = 100)
    private String venueName;

    @Column(length = 80)
    private String buildingName;

    @Column(length = 40)
    private String roomNo;

    @Column(nullable = false, length = 30)
    private String blockType;

    @Column(nullable = false, length = 100)
    private String blockName;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String reason;

    @Column(length = 64)
    private String clientRequestId;

    @Column(length = 500)
    private String cancelReason;

    @Column(length = 64)
    private String cancelledBy;

    @Column
    private LocalDateTime cancelledAt;
}
