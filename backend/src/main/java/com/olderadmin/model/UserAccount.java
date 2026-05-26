package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "user_account")
public class UserAccount extends BaseEntity {

    @Column(nullable = false, length = 20)
    private String userType;

    @Column(length = 64)
    private String displayName;

    @Column(length = 64)
    private String realName;

    @Column(length = 20)
    private String mobile;

    @Column(length = 16)
    private String gender;

    @Column
    private LocalDate birthDate;

    @Column(length = 128)
    private String formerUnit;

    @Column(length = 64)
    private String rankLevel;

    @Column(length = 32)
    private String idCardNo;

    @Column(length = 500)
    private String idCardFrontUrl;

    @Column(length = 500)
    private String idCardBackUrl;

    @Column(nullable = false, length = 20)
    private String verifyStatus = "UNVERIFIED";

    @Column(nullable = false, length = 20)
    private String accountStatus = "ENABLED";

    @Column(length = 20)
    private String roleCode;

    @Column(length = 64)
    private String reviewedBy;

    @Column(length = 500)
    private String reviewRemark;

    @Column
    private LocalDateTime reviewedAt;

    @Column
    private LocalDateTime lastLoginAt;

    @Column(nullable = false)
    private Integer deletedFlag = 0;
}
