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
@Table(name = "elder_review_history", indexes = {
        @Index(name = "idx_elder_review_history_user", columnList = "userId,createdAt"),
        @Index(name = "idx_elder_review_history_action", columnList = "actionType,createdAt")
})
public class ElderReviewHistory extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 32)
    private String actionType;

    @Column(length = 32)
    private String fromVerifyStatus;

    @Column(length = 32)
    private String toVerifyStatus;

    @Column(length = 32)
    private String fromAccountStatus;

    @Column(length = 32)
    private String toAccountStatus;

    @Column(length = 64)
    private String reviewedBy;

    @Column(length = 500)
    private String reviewRemark;

    @Column(length = 128)
    private String snapshotRealName;

    @Column(length = 32)
    private String snapshotMobile;

    @Column(length = 16)
    private String snapshotGender;

    @Column(length = 128)
    private String snapshotFormerUnit;

    @Column(length = 64)
    private String snapshotRankLevel;
}
