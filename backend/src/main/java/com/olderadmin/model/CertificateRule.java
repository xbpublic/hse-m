package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "certificate_rule")
public class CertificateRule extends BaseEntity {
    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 80)
    private String certificateTypeName;

    @Column(nullable = false)
    private Integer processingDays = 3;

    @Column(nullable = false)
    private Integer needPhoto = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String materialRequirement;

    @Column(length = 300)
    private String description;
}
