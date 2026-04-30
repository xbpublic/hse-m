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
@Table(name = "sms_code_log", indexes = {
        @Index(name = "idx_sms_mobile_scene", columnList = "mobile,scene,createdAt"),
        @Index(name = "idx_sms_expire", columnList = "expireAt")
})
public class SmsCodeLog extends BaseEntity {

    @Column(nullable = false, length = 20)
    private String mobile;

    @Column(nullable = false, length = 20)
    private String scene;

    @Column(nullable = false, length = 255)
    private String codeHash;

    @Column(nullable = false)
    private LocalDateTime expireAt;

    @Column(nullable = false)
    private Integer usedFlag = 0;

    @Column(length = 64)
    private String sendIp;

    @Column(length = 128)
    private String sendDeviceId;

    @Column
    private LocalDateTime verifyAt;
}
