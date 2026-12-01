-- V17：考试会话到期扫描与保存/交卷行锁所需索引。
ALTER TABLE exam_session
    ADD INDEX idx_exam_session_status_deadline (status, deadline);
