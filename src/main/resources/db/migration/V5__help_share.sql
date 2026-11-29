-- ==============================================================================
-- V5：Sprint 5 一键求助与分享链接（需求说明书 11 章数据模型）+ Sprint 6 sys_config
-- ==============================================================================

-- 求助单（SRS help_request）：掩码上下文归档为冻结现场，独立于学生真实工作区
CREATE TABLE IF NOT EXISTS help_request (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    workspace_id BIGINT NOT NULL COMMENT '来源工作区',
    student_id BIGINT NOT NULL COMMENT '提问学生',
    course_id BIGINT NOT NULL COMMENT '课程（教师可见范围）',
    snapshot_id BIGINT NULL COMMENT '关联快照（可选：求助源自某提交时）',
    title VARCHAR(128) NOT NULL COMMENT '问题标题',
    description VARCHAR(2048) NULL COMMENT '问题描述',
    error_tags VARCHAR(512) NULL COMMENT '错误类型标签：语法错误/资源404/跨域/CDN加载失败/DOM未就绪/逻辑错误（FR-07-03 自动归类）',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待处理 / LOCATED 已定位 / RESOLVED 已解决 / CLOSED 已关闭（FR-06-15）',
    assignee_id BIGINT NULL COMMENT '受理教师',
    archive_key VARCHAR(512) NULL COMMENT '掩码上下文归档存储键（file:// 或 MinIO，FR-06-07）',
    archive_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    page_capture_key VARCHAR(512) NULL COMMENT '页面渲染快照截图存储键（FR-06-04）',
    dom_digest MEDIUMTEXT NULL COMMENT 'DOM 摘要（FR-06-04）',
    viewport VARCHAR(64) NULL COMMENT '视口尺寸（FR-06-05）',
    context_json MEDIUMTEXT NULL COMMENT '环境上下文：浏览器/CDN版本/commit/分支/课程配置（FR-06-05）',
    masked_count INT NOT NULL DEFAULT 0 COMMENT '脱敏文件数（FR-06-06）',
    excluded_count INT NOT NULL DEFAULT 0 COMMENT '排除文件数（FR-06-06）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_hr_course_status (course_id, status, created_at),
    INDEX idx_hr_student (student_id),
    INDEX idx_hr_ws (workspace_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '求助单';

-- 分享链接（SRS share_link）：8 位不可枚举短码，撤销后全部 URL 立即失效（FR-06-09）
CREATE TABLE IF NOT EXISTS share_link (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    help_request_id BIGINT NOT NULL,
    short_code VARCHAR(16) NOT NULL COMMENT '8 位加密随机短码（FR-06-07）',
    scope VARCHAR(16) NOT NULL DEFAULT 'COURSE_STAFF' COMMENT 'SELF 仅本人 / COURSE_STAFF 本课程教师助教 / PASSWORD 凭口令',
    password_hash VARCHAR(100) NULL COMMENT '口令 BCrypt（PASSWORD scope）',
    allow_download TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许下载归档（FR-06-08）',
    expires_at DATETIME NOT NULL COMMENT '有效期（默认 7 天，FR-06-08）',
    revoked TINYINT NOT NULL DEFAULT 0,
    view_count INT NOT NULL DEFAULT 0 COMMENT '打开次数（FR-09-01）',
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sl_code (short_code),
    INDEX idx_sl_hr (help_request_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '分享链接';

-- 行内批注（SRS share_comment）：文件+行锚点，支持回复线程（FR-06-13）
CREATE TABLE IF NOT EXISTS share_comment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    help_request_id BIGINT NOT NULL,
    file_path VARCHAR(512) NULL COMMENT '锚点文件（NULL=整单评论）',
    line_no INT NULL COMMENT '锚点行号（AC-10/FR-06-13）',
    content VARCHAR(2048) NOT NULL,
    author_id BIGINT NOT NULL,
    parent_id BIGINT NULL COMMENT '回复线程',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_sc_hr (help_request_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '行内批注';

-- 页面渲染采集（SRS page_capture）
CREATE TABLE IF NOT EXISTS page_capture (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    help_request_id BIGINT NOT NULL,
    snapshot_id BIGINT NULL,
    storage_key VARCHAR(512) NULL COMMENT '截图存储键',
    viewport VARCHAR(64) NULL,
    dom_digest MEDIUMTEXT NULL COMMENT 'DOM 摘要（出错时页面结构快照）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '页面渲染采集';

-- 平台配置（FR-09-03 管理后台可配置项）
CREATE TABLE IF NOT EXISTS sys_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_key VARCHAR(64) NOT NULL,
    config_value VARCHAR(2048) NOT NULL,
    description VARCHAR(256) NULL,
    updated_by BIGINT NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_cfg_key (config_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '平台配置';
