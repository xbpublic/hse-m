package com.olderadmin.repository;

import com.olderadmin.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop5ByOrderByPublishTimeDesc();

    List<Notification> findByTargetTypeOrderByPublishTimeDesc(String targetType);

    List<Notification> findByTargetTypeAndTargetIdOrderByPublishTimeDesc(String targetType, Long targetId);

    long countByPublishTimeBetween(LocalDateTime start, LocalDateTime end);
}
