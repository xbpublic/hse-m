package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "venue_equipment", uniqueConstraints = {
        @UniqueConstraint(name = "uk_venue_equipment", columnNames = {"venue_id", "equipment_id"})
})
public class VenueEquipment extends BaseEntity {
    @Column(name = "venue_id", nullable = false)
    private Long venueId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(nullable = false)
    private Integer quantityTotal = 0;

    @Column(nullable = false)
    private Integer quantityAvailable = 0;

    @Column(nullable = false)
    private Integer reservableFlag = 1;

    @Column(nullable = false)
    private Integer conflictFlag = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 300)
    private String remark;
}
