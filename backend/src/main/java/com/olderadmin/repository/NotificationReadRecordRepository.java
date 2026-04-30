package com.olderadmin.repository;

import com.olderadmin.model.NotificationReadRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationReadRecordRepository extends JpaRepository<NotificationReadRecord, Long> {
    List<NotificationReadRecord> findByUserIdAndNotificationIdIn(Long userId, Collection<Long> notificationIds);

    Optional<NotificationReadRecord> findByUserIdAndNotificationId(Long userId, Long notificationId);
}
