package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "wechat_subscription_send_log",
        uniqueConstraints = @UniqueConstraint(name = "uk_wechat_sub_send_batch_booking_template",
                columnNames = {"batchKey", "bookingId", "templateId"}),
        indexes = {
                @Index(name = "idx_wechat_sub_send_batch", columnList = "batchKey,sendStatus"),
                @Index(name = "idx_wechat_sub_send_user", columnList = "userId,reminderDate"),
                @Index(name = "idx_wechat_sub_send_booking", columnList = "bookingId,sendStatus"),
                @Index(name = "idx_wechat_sub_send_status", columnList = "sendStatus,createdAt")
        })
public class WechatSubscriptionSendLog extends BaseEntity {

    @Column(nullable = false, length = 64)
    private String batchKey;

    @Column(nullable = false, length = 20)
    private String reminderType;

    @Column(nullable = false)
    private LocalDate reminderDate;

    @Column(nullable = false)
    private Long userId;

    @Column
    private Long bookingId;

    @Column
    private Long occurrenceId;

    @Column(length = 64)
    private String userName;

    @Column(length = 20)
    private String userMobile;

    @Column(nullable = false, length = 128)
    private String templateId;

    @Column(length = 128)
    private String openid;

    @Column(length = 128)
    private String unionid;

    @Column(nullable = false)
    private Integer bookingCount = 0;

    @Column(length = 300)
    private String bookingIds;

    @Column(length = 120)
    private String activityTitle;

    @Column(length = 100)
    private String venueName;

    @Column(length = 64)
    private String activityTimeText;

    @Column(length = 300)
    private String summaryText;

    @Column(nullable = false, length = 40)
    private String sendStatus = "PENDING";

    @Column
    private Integer wechatErrcode;

    @Column(length = 300)
    private String wechatErrmsg;

    @Column(length = 128)
    private String wechatMsgId;

    @Column
    private LocalDateTime scheduledAt;

    @Column
    private LocalDateTime sentAt;

    @Column(nullable = false)
    private Integer retryCount = 0;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String requestPayload;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String responsePayload;
}
