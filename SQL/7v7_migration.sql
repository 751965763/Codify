-- ============================================================
-- ShellForge V7 增量迁移脚本（已存在库使用，新库请直接用 init_all.sql）
-- 说明：
--   1) 本脚本对"已存在 V3~V6 数据的库"幂等执行。
--   2) 运行前建议备份数据库。
--   3) 时间基线固定，保证种子可重复。主机管理
-- ============================================================

SET @seed_time = '2025-01-01 00:00:00';
SET @db = DATABASE();

-- ---------------- 1. sys_ai_config 新表（幂等） ----------------
CREATE TABLE IF NOT EXISTS sys_ai_config (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '配置ID（固定 id=1，应用层保证单行）',
  provider     VARCHAR(64)    NOT NULL COMMENT '大模型提供商标识（openai/hunyuan/ollama/custom）',
  base_url     VARCHAR(512)   NOT NULL COMMENT 'API Base URL',
  api_key_enc  VARCHAR(512)   NOT NULL COMMENT 'API Key（AES-256-GCM 加密存储）',
  model_name   VARCHAR(128)   NOT NULL COMMENT '模型名称（如 gpt-4o/hunyuan-pro/llama3:8b）',
  created_at   DATETIME       NOT NULL COMMENT '创建时间',
  updated_at   DATETIME       NOT NULL COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI配置（系统全局单行配置）';

-- ---------------- 2. exam_record 新增 AI 评分字段（幂等） ----------------
-- ai_score: 仅缺失时追加
SET @ai_score_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = @db AND table_name = 'exam_record' AND column_name = 'ai_score'
);
SET @add_ai_score_sql = IF(
  @ai_score_exists = 0,
  'ALTER TABLE exam_record ADD COLUMN ai_score INT NULL COMMENT ''AI评分得分（NULL=未进行AI评分）'' AFTER score_detail',
  'SELECT 1'
);
PREPARE stmt_add_ai_score FROM @add_ai_score_sql;
EXECUTE stmt_add_ai_score;
DEALLOCATE PREPARE stmt_add_ai_score;

-- ai_score_detail: 仅缺失时追加
SET @ai_detail_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = @db AND table_name = 'exam_record' AND column_name = 'ai_score_detail'
);
SET @add_ai_detail_sql = IF(
  @ai_detail_exists = 0,
  'ALTER TABLE exam_record ADD COLUMN ai_score_detail TEXT NULL COMMENT ''AI评分明细（JSON: {score,maxScore,comment,deductions}）'' AFTER ai_score',
  'SELECT 1'
);
PREPARE stmt_add_ai_detail FROM @add_ai_detail_sql;
EXECUTE stmt_add_ai_detail;
DEALLOCATE PREPARE stmt_add_ai_detail;

-- ---------------- 3. V7 权限码种子（幂等，INSERT IGNORE） ----------------
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  ('ai:config',             'AI配置查看',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('ai:config:save',        'AI配置保存',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('ai:grade',              'AI评分',             'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- V7 AI配置菜单（挂到 menu:system 下）
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at)
SELECT 'menu:system:ai-config', 'AI配置', 'MENU', '/system/ai-config',
  (SELECT id FROM permission WHERE code = 'menu:system'), 36, 'lucide:bot', 1, @seed_time, @seed_time
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE code = 'menu:system:ai-config');

-- ---------------- 4. 授予 super-admin 全部 V7 新码（幂等） ----------------
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN ('ai:config', 'ai:config:save', 'ai:grade', 'menu:system:ai-config');
