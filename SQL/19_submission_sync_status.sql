-- V16 独立手工升级脚本（SQL/19）：兼容未使用 Flyway 的环境，可重复执行。
-- 与 V16__submission_sync_status.sql 等价；历史记录默认 SYNCED，新记录由应用写 PENDING。

SET @ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE code_submission ADD COLUMN sync_status VARCHAR(16) NOT NULL DEFAULT ''SYNCED'' COMMENT ''PENDING 待同步 / SYNCED 已同步 / FAILED 同步失败'' AFTER status',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'code_submission' AND COLUMN_NAME = 'sync_status'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE code_submission ADD COLUMN sync_fail_reason VARCHAR(512) NULL COMMENT ''同步失败原因（脱敏，供学生与教师查看及重试）'' AFTER sync_status',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'code_submission' AND COLUMN_NAME = 'sync_fail_reason'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE code_submission ADD COLUMN synced_at DATETIME NULL COMMENT ''最近一次同步成功时间'' AFTER sync_fail_reason',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'code_submission' AND COLUMN_NAME = 'synced_at'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
