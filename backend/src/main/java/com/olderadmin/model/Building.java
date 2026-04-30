package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "building")
public class Building extends BaseEntity {
    @Column(nullable = false, unique = true, length = 40)
    private String buildingCode;

    @Column(nullable = false, length = 80)
    private String buildingName;

    @Column(length = 40)
    private String campusCode;

    @Column(length = 200)
    private String address;

    @Column
    private Integer floorCount;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String description;
}
