package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "position_config")
public class Position extends BaseEntity {
    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private Long departmentId;

    @Column(length = 40)
    private String levelName;

    @Column(length = 300)
    private String description;

    @Column(nullable = false)
    private Integer status = 1;

    @Transient
    private String departmentName;
}
