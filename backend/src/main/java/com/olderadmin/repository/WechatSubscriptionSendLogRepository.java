package com.olderadmin.repository;

import com.olderadmin.model.WechatSubscriptionSendLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.Optional;

public interface WechatSubscriptionSendLogRepository extends JpaRepository<WechatSubscriptionSendLog, Long>, JpaSpecificationExecutor<WechatSubscriptionSendLog> {
    Optional<WechatSubscriptionSendLog> findByBatchKeyAndUserIdAndTemplateId(String batchKey, Long userId, String templateId);

    long countByBatchKeyAndSendStatus(String batchKey, String sendStatus);

    long countByReminderDateAndReminderTypeAndSendStatus(LocalDate reminderDate, String reminderType, String sendStatus);
}
