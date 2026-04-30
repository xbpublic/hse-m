package com.olderadmin.repository;

import com.olderadmin.model.NotificationArchiveRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationArchiveRecordRepository extends JpaRepository<NotificationArchiveRecord, Long> {
    List<NotificationArchiveRecord> findByUserIdAndNotificationIdIn(Long userId, Collection<Long> notificationIds);

    Optional<NotificationArchiveRecord> findByUserIdAndNotificationId(Long userId, Long notificationId);
}
