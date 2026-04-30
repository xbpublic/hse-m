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
@Table(name = "notification_archive_record",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_archive", columnNames = {"userId", "notificationId"}),
        indexes = {
                @Index(name = "idx_notification_archive_user", columnList = "userId,createdAt"),
                @Index(name = "idx_notification_archive_notification", columnList = "notificationId")
        })
public class NotificationArchiveRecord extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long notificationId;

    @Column(nullable = false)
    private LocalDateTime archivedAt;
}
