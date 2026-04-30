package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "login_audit_log", indexes = {
        @Index(name = "idx_login_created", columnList = "createdAt"),
        @Index(name = "idx_login_user", columnList = "userId,createdAt"),
        @Index(name = "idx_login_method", columnList = "loginMethod,successFlag,createdAt")
})
public class LoginAuditLog extends BaseEntity {

    @Column
    private Long userId;

    @Column(length = 64)
    private String username;

    @Column(length = 20)
    private String userType;

    @Column(nullable = false, length = 20)
    private String loginMethod;

    @Column(nullable = false, length = 20)
    private String loginChannel;

    @Column(nullable = false)
    private Integer successFlag;

    @Column(length = 50)
    private String failureCode;

    @Column(length = 255)
    private String failureReason;

    @Column(length = 64)
    private String ip;

    @Column(length = 500)
    private String userAgent;

    @Column(length = 128)
    private String deviceId;

    @Column
    private Integer riskScore;

    @Column(length = 64)
    private String traceId;
}
