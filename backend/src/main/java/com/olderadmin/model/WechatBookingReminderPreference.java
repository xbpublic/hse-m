package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "wechat_booking_reminder_preference",
        uniqueConstraints = @UniqueConstraint(name = "uk_wechat_booking_reminder_booking", columnNames = "bookingId"),
        indexes = {
                @Index(name = "idx_wechat_booking_reminder_user", columnList = "userId,authStatus,enabledFlag"),
                @Index(name = "idx_wechat_booking_reminder_occurrence", columnList = "occurrenceId"),
                @Index(name = "idx_wechat_booking_reminder_template", columnList = "templateId,authStatus,enabledFlag,notifiedAt")
        })
public class WechatBookingReminderPreference extends BaseEntity {

    @Column(nullable = false)
    private Long bookingId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long occurrenceId;

    @Column(nullable = false, length = 128)
    private String templateId;

    @Column(nullable = false, length = 40)
    private String scene = "ACTIVITY_REMINDER";

    @Column(nullable = false, length = 30)
    private String authStatus = "UNKNOWN";

    @Column(nullable = false)
    private Integer enabledFlag = 0;

    @Column(length = 128)
    private String openid;

    @Column(length = 128)
    private String unionid;

    @Column(length = 64)
    private String source;

    @Column
    private LocalDateTime requestedAt;

    @Column
    private LocalDateTime lastAcceptedAt;

    @Column
    private LocalDateTime lastRejectedAt;

    @Column
    private LocalDateTime notifiedAt;

    @Column(length = 300)
    private String remark;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String rawResult;
}
