-- ==============================================================================
-- V3：Sprint 2 在线工作区与预览沙箱（需求说明书 11 章 V1.1 命名空间模型）
-- ==============================================================================

-- 工作空间（SRS ws_workspace：V1.1 由容器模型改为命名空间模型）
CREATE TABLE IF NOT EXISTS ws_workspace (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '归属学生',
    course_id BIGINT NOT NULL COMMENT '归属课程',
    namespace VARCHAR(64) NOT NULL COMMENT '隔离标识：c{courseId}-u{userId}，同时是预览子域前缀',
    dir_path VARCHAR(512) NOT NULL COMMENT '服务端目录（相对 workspace.base-dir）',
    preview_domain VARCHAR(255) NOT NULL COMMENT '预览子域完整地址（由 url-template 生成）',
    runtime_mode VARCHAR(16) NOT NULL DEFAULT 'static' COMMENT 'static 静态预览 / ondemand 按需容器（FR-03A）',
    size_bytes BIGINT NOT NULL DEFAULT 0 COMMENT '目录用量（FR-09-03 配额）',
    last_active_at DATETIME NULL COMMENT '最近活跃时间（FR-02-10）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ws_namespace (namespace),
    UNIQUE KEY uk_ws_user_course (user_id, course_id),
    INDEX idx_ws_course (course_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '工作空间（命名空间模型）';

-- 浏览器错误（SRS browser_error：预览页注入脚本采集，Sprint 5 求助单引用）
CREATE TABLE IF NOT EXISTS browser_error (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    workspace_id BIGINT NOT NULL COMMENT '归属工作区',
    snapshot_id BIGINT NULL COMMENT '关联快照（Sprint 3 后使用）',
    type VARCHAR(32) NOT NULL COMMENT 'error / rejection / console / request',
    message VARCHAR(2048) NOT NULL COMMENT '错误消息（截断保护）',
    file_path VARCHAR(512) NULL COMMENT '出错文件（堆栈映射 AC-10）',
    line_no INT NULL COMMENT '出错行号',
    level VARCHAR(16) NOT NULL DEFAULT 'error' COMMENT 'error / warn / info',
    captured_at DATETIME NOT NULL COMMENT '浏览器侧采集时间',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_be_workspace (workspace_id),
    INDEX idx_be_captured (captured_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '浏览器错误采集';

-- 编辑会话（SRS ws_session：工作台打开/关闭留痕，FR-02-10 秒级恢复依据）
CREATE TABLE IF NOT EXISTS ws_session (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    workspace_id BIGINT NOT NULL COMMENT '归属工作区',
    opened_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at DATETIME NULL,
    client_ip VARCHAR(64) NULL,
    INDEX idx_ws_session_workspace (workspace_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '编辑会话';
