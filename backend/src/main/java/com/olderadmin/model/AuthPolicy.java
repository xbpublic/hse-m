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
@Table(name = "auth_policy", uniqueConstraints = @UniqueConstraint(name = "uk_scope", columnNames = {"scopeType", "scopeValue"}))
public class AuthPolicy extends BaseEntity {

    @Column(nullable = false, length = 20)
    private String scopeType;

    @Column(nullable = false, length = 50)
    private String scopeValue;

    @Column(nullable = false)
    private Integer allowPasswordLogin = 1;

    @Column(nullable = false)
    private Integer allowWechatLogin = 0;

    @Column(nullable = false)
    private Integer allowSmsLogin = 0;

    @Column(nullable = false)
    private Integer requireMfa = 0;

    @Column(nullable = false)
    private Integer maxFailCount = 5;

    @Column(nullable = false)
    private Integer lockMinutes = 15;

    @Column(nullable = false)
    private Integer captchaAfterFailCount = 3;

    @Column(nullable = false)
    private Integer passwordExpireDays = 90;

    @Column(nullable = false)
    private Integer smsSendLimitPerHour = 5;
}
