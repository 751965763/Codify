-- ==============================================================================
-- V4：Sprint 3 代码快照 + Sprint 4 作业提交（需求说明书 11 章数据模型）
-- ==============================================================================

-- 快照元数据（SRS code_snapshot）：归档包入 MinIO，Git 历史入工作区仓库
CREATE TABLE IF NOT EXISTS code_snapshot (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    workspace_id BIGINT NOT NULL COMMENT '归属工作区',
    type VARCHAR(16) NOT NULL COMMENT 'AUTO 自动 / MANUAL 手动命名 / SUBMIT 提交归档 / GUARD 回滚前保护',
    label VARCHAR(128) NULL COMMENT '手动快照名称（FR-04-02）',
    storage_key VARCHAR(512) NULL COMMENT 'MinIO 对象键（MANUAL/SUBMIT 全量归档；AUTO 为 NULL 走 git 增量）',
    archive_status VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT 'NONE / PENDING 待上传重试 / DONE / FAILED',
    archive_fail_reason VARCHAR(512) NULL COMMENT '归档失败原因（FR-04-07 超限 / MinIO 不可达）',
    git_commit VARCHAR(64) NOT NULL COMMENT '快照对应的工作区仓库 commit 号',
    file_count INT NOT NULL DEFAULT 0 COMMENT '文件数（AUTO=变更文件数，其余=全量文件数）',
    size_bytes BIGINT NOT NULL DEFAULT 0 COMMENT '字节数（AUTO=变更量，其余=归档包大小）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_cs_ws_time (workspace_id, created_at),
    INDEX idx_cs_archive (archive_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '代码快照';

-- 作业定义（SRS edu_assignment）
CREATE TABLE IF NOT EXISTS edu_assignment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL COMMENT '归属课程',
    title VARCHAR(128) NOT NULL COMMENT '作业标题',
    description VARCHAR(1024) NULL COMMENT '作业说明',
    template_path VARCHAR(256) NULL COMMENT '初始模板路径（空=沿用课程模板，FR-05-01）',
    cdn_allowlist TEXT NULL COMMENT 'CDN 白名单（覆盖课程默认）',
    deadline DATETIME NULL COMMENT '截止时间（FR-05-01）',
    allow_late TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许迟交（FR-05-04）',
    max_attempts INT NOT NULL DEFAULT 3 COMMENT '允许提交次数',
    engineering_mode TINYINT NOT NULL DEFAULT 0 COMMENT '工程化模式（FR-03A，默认关闭）',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1 发布 / 0 归档',
    created_by BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ea_course (course_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '作业定义';

-- 作业提交（SRS code_submission）：默认以最后一次有效提交为评分依据（FR-05-06）
CREATE TABLE IF NOT EXISTS code_submission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assignment_id BIGINT NOT NULL COMMENT '作业',
    workspace_id BIGINT NOT NULL COMMENT '学生工作区',
    student_id BIGINT NOT NULL COMMENT '学生',
    snapshot_id BIGINT NOT NULL COMMENT '提交归档快照（完整文件清单 + commit）',
    attempt_no INT NOT NULL COMMENT '提交序号（作业内递增）',
    git_commit VARCHAR(64) NOT NULL COMMENT 'commit 号（FR-05-02/03）',
    status VARCHAR(16) NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED 按时 / LATE 迟交',
    late_reason VARCHAR(256) NULL COMMENT '迟交原因（FR-05-04）',
    score INT NULL COMMENT '成绩（0-100）',
    comment VARCHAR(1024) NULL COMMENT '教师评语',
    graded_by BIGINT NULL,
    submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    graded_at DATETIME NULL,
    UNIQUE KEY uk_sub_attempt (assignment_id, student_id, attempt_no),
    INDEX idx_sub_assignment (assignment_id, student_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '作业提交';

-- 站内消息（SRS sys_message，FR-05-07/FR-08-01）
CREATE TABLE IF NOT EXISTS sys_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '接收用户',
    type VARCHAR(32) NOT NULL COMMENT 'SUBMIT_SUCCESS / SUBMIT_FAIL / COMMENT_REPLY 等',
    payload_json VARCHAR(2048) NULL COMMENT '消息载荷（JSON）',
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_msg_user (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '站内消息';
