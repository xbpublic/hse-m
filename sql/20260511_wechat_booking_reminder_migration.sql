-- 一预约一微信通知迁移脚本
-- 执行库：olderadmin_fresh
-- 建议执行方式：
-- mysql -uroot -p -h127.0.0.1 -P33060 olderadmin_fresh < sql/20260511_wechat_booking_reminder_migration.sql

CREATE TABLE IF NOT EXISTS wechat_booking_reminder_preference (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    booking_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    occurrence_id BIGINT NOT NULL,
    template_id VARCHAR(128) NOT NULL,
    scene VARCHAR(40) NOT NULL DEFAULT 'ACTIVITY_REMINDER',
    auth_status VARCHAR(30) NOT NULL DEFAULT 'UNKNOWN',
    enabled_flag INT NOT NULL DEFAULT 0,
    openid VARCHAR(128) NULL,
    unionid VARCHAR(128) NULL,
    source VARCHAR(64) NULL,
    requested_at DATETIME(6) NULL,
    last_accepted_at DATETIME(6) NULL,
    last_rejected_at DATETIME(6) NULL,
    notified_at DATETIME(6) NULL,
    remark VARCHAR(300) NULL,
    raw_result TEXT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wechat_booking_reminder_booking (booking_id),
    KEY idx_wechat_booking_reminder_user (user_id, auth_status, enabled_flag),
    KEY idx_wechat_booking_reminder_occurrence (occurrence_id),
    KEY idx_wechat_booking_reminder_template (template_id, auth_status, enabled_flag, notified_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @schema_name = DATABASE();

SELECT COUNT(*) INTO @has_booking_id
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = @schema_name
  AND TABLE_NAME = 'wechat_subscription_send_log'
  AND COLUMN_NAME = 'booking_id';
SET @sql = IF(@has_booking_id = 0,
    'ALTER TABLE wechat_subscription_send_log ADD COLUMN booking_id BIGINT NULL AFTER user_id',
    'SELECT ''booking_id already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT COUNT(*) INTO @has_occurrence_id
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = @schema_name
  AND TABLE_NAME = 'wechat_subscription_send_log'
  AND COLUMN_NAME = 'occurrence_id';
SET @sql = IF(@has_occurrence_id = 0,
    'ALTER TABLE wechat_subscription_send_log ADD COLUMN occurrence_id BIGINT NULL AFTER booking_id',
    'SELECT ''occurrence_id already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT COUNT(*) INTO @has_old_unique
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = @schema_name
  AND TABLE_NAME = 'wechat_subscription_send_log'
  AND INDEX_NAME = 'uk_wechat_sub_send_batch_user_template';
SET @sql = IF(@has_old_unique > 0,
    'DROP INDEX uk_wechat_sub_send_batch_user_template ON wechat_subscription_send_log',
    'SELECT ''old unique index already removed''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT COUNT(*) INTO @has_new_unique
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = @schema_name
  AND TABLE_NAME = 'wechat_subscription_send_log'
  AND INDEX_NAME = 'uk_wechat_sub_send_batch_booking_template';
SET @sql = IF(@has_new_unique = 0,
    'CREATE UNIQUE INDEX uk_wechat_sub_send_batch_booking_template ON wechat_subscription_send_log (batch_key, booking_id, template_id)',
    'SELECT ''new unique index already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT COUNT(*) INTO @has_booking_index
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = @schema_name
  AND TABLE_NAME = 'wechat_subscription_send_log'
  AND INDEX_NAME = 'idx_wechat_sub_send_booking';
SET @sql = IF(@has_booking_index = 0,
    'CREATE INDEX idx_wechat_sub_send_booking ON wechat_subscription_send_log (booking_id, send_status)',
    'SELECT ''booking index already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
