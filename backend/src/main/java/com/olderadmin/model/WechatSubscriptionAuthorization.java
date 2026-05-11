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
@Table(name = "wechat_subscription_authorization",
        uniqueConstraints = @UniqueConstraint(name = "uk_wechat_sub_auth_user_template", columnNames = {"userId", "templateId"}),
        indexes = {
                @Index(name = "idx_wechat_sub_auth_user", columnList = "userId"),
                @Index(name = "idx_wechat_sub_auth_status", columnList = "templateId,authStatus,enabledFlag")
        })
public class WechatSubscriptionAuthorization extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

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

    @Column(length = 300)
    private String remark;
}
