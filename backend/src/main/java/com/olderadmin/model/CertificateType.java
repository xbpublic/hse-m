package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "certificate_type")
public class CertificateType extends BaseEntity {
    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 500)
    private String guide;

    @Column(nullable = false)
    private Integer status = 1;
}
