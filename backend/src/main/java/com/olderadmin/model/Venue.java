package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "venue")
public class Venue extends BaseEntity {
    @Column
    private Long buildingId;

    @Column(length = 40)
    private String buildingCode;

    @Column(length = 80)
    private String buildingName;

    @Column
    private Integer floorNo;

    @Column(length = 40)
    private String floorLabel;

    @Column(length = 40)
    private String roomNo;

    @Column(length = 60, unique = true)
    private String roomCode;

    @Column(length = 60)
    private String doorplateNo;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 40)
    private String type;

    @Column(nullable = false)
    private Integer capacity;

    @Column(length = 200)
    private String location;

    @Column(precision = 10, scale = 2)
    private java.math.BigDecimal areaSquareMeters;

    @Column(length = 10)
    private String openTime;

    @Column(length = 10)
    private String closeTime;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String description;

    @Column
    private Integer supportsRecurring = 1;

    @Column
    private Integer minBookingMinutes;

    @Column
    private Integer maxBookingMinutes;

    @Column
    private Long managerUserId;

    @Column(length = 1000)
    private String equipmentSummary;
}
