-- V16：作业提交的本地课程仓库 / Gitea 同步状态闭环。
-- 历史记录默认视为已同步；新提交由应用显式写入 PENDING。
ALTER TABLE code_submission
    ADD COLUMN sync_status VARCHAR(16) NOT NULL DEFAULT 'SYNCED'
        COMMENT 'PENDING 待同步 / SYNCED 已同步 / FAILED 同步失败' AFTER status,
    ADD COLUMN sync_fail_reason VARCHAR(512) NULL
        COMMENT '同步失败原因（脱敏，供学生与教师查看及重试）' AFTER sync_status,
    ADD COLUMN synced_at DATETIME NULL
        COMMENT '最近一次同步成功时间' AFTER sync_fail_reason;
