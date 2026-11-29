-- ==============================================================================
-- V2：Sprint 1 教学组织模型 + 刷新令牌（需求说明书 11 章数据模型）
-- 说明：框架基线表（user/role/permission/sys_menu/exam 等）由 V1__baseline_schema.sql
--       建立并经 DataInitializer 兜底；本迁移只新增教学与认证增量表。
-- ==============================================================================

-- 课程（SRS edu_course）
CREATE TABLE IF NOT EXISTS edu_course (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL COMMENT '课程编号，预览命名空间的一部分',
    name VARCHAR(128) NOT NULL COMMENT '课程名称',
    description VARCHAR(512) NULL COMMENT '课程简介',
    term VARCHAR(32) NULL COMMENT '学期，如 2026春',
    template_type VARCHAR(16) NOT NULL DEFAULT 'VUE' COMMENT '课程模板：VUE / JQUERY / EMPTY',
    cdn_allowlist TEXT NULL COMMENT 'CDN 白名单（JSON 数组，覆盖全局默认）',
    preview_base VARCHAR(255) NULL COMMENT '预览域基名，NULL 时用全局 codify.preview.url-template',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1 启用 0 归档',
    created_by BIGINT NULL COMMENT '创建人',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_edu_course_code (code),
    INDEX idx_edu_course_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '课程';

-- 班级（SRS edu_class）
CREATE TABLE IF NOT EXISTS edu_class (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL COMMENT '所属课程',
    name VARCHAR(64) NOT NULL COMMENT '班级名称',
    term VARCHAR(32) NULL COMMENT '学期',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_class_course (course_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '班级';

-- 选课关系（SRS edu_enrollment）
CREATE TABLE IF NOT EXISTS edu_enrollment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL COMMENT '课程',
    class_id BIGINT NULL COMMENT '班级',
    user_id BIGINT NOT NULL COMMENT '学生用户',
    enrolled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_enroll_course_user (course_id, user_id),
    INDEX idx_enroll_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '选课关系';

-- 教师任课关系（SRS 权限矩阵：教师按任课范围取数）
CREATE TABLE IF NOT EXISTS edu_teacher_course (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL COMMENT '课程',
    user_id BIGINT NOT NULL COMMENT '教师用户',
    UNIQUE KEY uk_teacher_course (course_id, user_id),
    INDEX idx_tc_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '教师任课关系';

-- 刷新令牌（FR-01-02：访问令牌 ≤30 分钟，刷新令牌走 HttpOnly Cookie）
CREATE TABLE IF NOT EXISTS sys_refresh_token (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '归属用户',
    token_hash CHAR(64) NOT NULL COMMENT 'SHA-256 hex（明文 token 不入库）',
    expires_at DATETIME NOT NULL COMMENT '过期时间（默认 7 天）',
    revoked TINYINT NOT NULL DEFAULT 0 COMMENT '1 已撤销/已轮换',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_rt_hash (token_hash),
    INDEX idx_rt_user (user_id),
    INDEX idx_rt_expires (expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '刷新令牌';
