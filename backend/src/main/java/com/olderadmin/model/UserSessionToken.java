package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "user_session_token", indexes = {
        @Index(name = "idx_session_user", columnList = "userId"),
        @Index(name = "idx_session_hash", columnList = "refreshTokenHash"),
        @Index(name = "idx_session_device", columnList = "userId,deviceId")
})
public class UserSessionToken extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 128)
    private String refreshTokenHash;

    @Column(length = 64)
    private String deviceId;

    @Column(nullable = false, length = 20)
    private String loginMethod;

    @Column(nullable = false)
    private LocalDateTime expireAt;

    @Column(nullable = false)
    private Integer revokedFlag = 0;

    @Column
    private LocalDateTime revokedAt;

    @Column
    private LocalDateTime lastRefreshAt;

    @Column(length = 64)
    private String lastAccessIp;

    @Column(length = 512)
    private String userAgent;
}
