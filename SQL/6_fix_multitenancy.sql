-- ============================================================
-- ShellForge V6 多租户数据隔离迁移
-- 修复：host_group / quick_command_group / host 缺 user_id；
--       exam_question 缺 visible_scope 与组织关联表
-- 执行前请备份数据库！
-- ============================================================

-- 1a. host_group 新增 user_id（按创建者隔离）
ALTER TABLE host_group ADD COLUMN user_id BIGINT NULL AFTER id;

-- 1b. quick_command_group 新增 user_id（按创建者隔离）
ALTER TABLE quick_command_group ADD COLUMN user_id BIGINT NULL AFTER id;

-- 1d. host 新增 user_id（按创建者隔离）
ALTER TABLE host ADD COLUMN user_id BIGINT NULL AFTER group_id;

-- 1e. exam_question 新增 visible_scope 字段
ALTER TABLE exam_question ADD COLUMN visible_scope VARCHAR(16) NOT NULL DEFAULT 'PUBLIC' AFTER is_online;

-- 1e. 考试题目-组织关联表（visible_scope = 'ORGANIZATION' 时使用）
CREATE TABLE IF NOT EXISTS exam_question_org (
    exam_question_id BIGINT NOT NULL,
    org_id            BIGINT NOT NULL,
    PRIMARY KEY (exam_question_id, org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 索引：按组织查询可见题目
CREATE INDEX idx_exam_question_org_org ON exam_question_org (org_id);

-- ============================================================
-- 权限码更新：为考试题目新增 exam:question:org:* 权限
-- ============================================================
-- （DataInitializer 已包含 exam:question:* 通配，如需要精细化可按需执行）
-- INSERT IGNORE INTO permission (code, name, type, status, created_at, updated_at)
-- VALUES ('exam:question:org:view', '考试题目组织可见权限', 'BUTTON', 1, NOW(), NOW());
