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
@Table(name = "certificate_application")
public class CertificateApplication extends BaseEntity {
    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long certificateTypeId;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(length = 1000)
    private String applyContent;

    @Column(length = 600)
    private String materials;

    @Column(length = 300)
    private String rejectReason;

    private LocalDateTime reviewTime;

    @Transient
    private String userName;
}
