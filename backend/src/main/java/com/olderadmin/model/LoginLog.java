package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "login_log")
public class LoginLog extends BaseEntity {
    @Column(nullable = false, length = 40)
    private String username;

    @Column(length = 40)
    private String realName;

    @Column(nullable = false, length = 20)
    private String loginStatus;

    @Column(length = 100)
    private String ip;

    @Column(length = 300)
    private String userAgent;

    @Column(length = 300)
    private String failureReason;
}
