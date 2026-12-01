-- V19：补齐版本查看、保留策略、归档重试和消息列表的复合索引。
ALTER TABLE code_submission
    ADD INDEX idx_sub_workspace_time (workspace_id, submitted_at);

ALTER TABLE code_snapshot
    ADD INDEX idx_cs_retention (workspace_id, type, created_at),
    ADD INDEX idx_cs_pending (archive_status, type, created_at);

ALTER TABLE sys_message
    ADD INDEX idx_msg_unread (user_id, read_at, created_at);
