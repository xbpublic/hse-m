package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "reservation_rule")
public class ReservationRule extends BaseEntity {
    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private Integer advanceDays = 2;

    @Column(nullable = false)
    private Integer maxDurationHours = 4;

    @Column(nullable = false)
    private Integer allowCancelHoursBefore = 12;

    @Column(nullable = false)
    private Integer requireApproval = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 300)
    private String description;
}
