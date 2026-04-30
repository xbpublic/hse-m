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
@Table(name = "auth_security_state",
        uniqueConstraints = @UniqueConstraint(name = "uk_security_user", columnNames = {"userId"}),
        indexes = @Index(name = "idx_security_user", columnList = "userId"))
public class AuthSecurityState extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Integer failCount = 0;

    @Column
    private LocalDateTime lockUntil;

    @Column(nullable = false)
    private Integer captchaRequired = 0;

    @Column(length = 64)
    private String lastFailIp;

    @Column
    private LocalDateTime lastFailAt;

    @Column(nullable = false, length = 20)
    private String riskLevel = "LOW";
}
