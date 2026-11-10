-- ============================================================
-- ShellForge V10 章节 + 学习时长 + 进度解锁 迁移（幂等，可重复执行）
-- 对应需求：卡片章节字段 / 学习时长(>=15s) / 按章节顺序解锁 / 进度展示
-- 执行方式：mysql -u root -p shellforge < SQL/10_chapter_learning.sql
-- 前置条件：V9 结构已存在（learning_card / sys_menu / permission / role 等）
-- 幂等保证：列存在性检测 + CREATE TABLE IF NOT EXISTS + INSERT IGNORE
-- ============================================================

-- ============================================================
-- Step 1: learning_card 扩展（章节 + 要求时长）
-- ============================================================
SET @c1 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'learning_card' AND COLUMN_NAME = 'chapter_id');
SET @s1 = IF(@c1 = 0,
  'ALTER TABLE learning_card ADD COLUMN chapter_id BIGINT NULL COMMENT ''所属章节ID'' AFTER status',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s1; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c2 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'learning_card' AND COLUMN_NAME = 'required_duration_sec');
SET @s2 = IF(@c2 = 0,
  'ALTER TABLE learning_card ADD COLUMN required_duration_sec INT NULL COMMENT ''要求学习时长(秒), >=15'' AFTER chapter_id',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s2; EXECUTE stmt; DEALLOCATE PREPARE stmt;

CREATE INDEX IF NOT EXISTS idx_lc_chapter ON learning_card (chapter_id);

-- ============================================================
-- Step 2: chapter 表（扁平有序）
-- ============================================================
-- 注意：chapter 为全局共享课程体系（产品确认无 user_id）；字段按产品最终清单
--       (id,name,description,sort,status,createdAt,updatedAt)，不含 created_by。
CREATE TABLE IF NOT EXISTS chapter (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '章节ID',
  name         VARCHAR(128) NOT NULL COMMENT '章节名称',
  description  VARCHAR(512) DEFAULT NULL COMMENT '描述',
  sort         INT NOT NULL DEFAULT 0 COMMENT '排序(升序, 越小越靠前)',
  status       TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态:1启用 0禁用',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_chapter_name (name),
  KEY idx_chapter_sort (sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习章节(扁平有序, 全局共享)';

-- ============================================================
-- Step 3: learning_record 表（按用户-卡片）
-- ============================================================
CREATE TABLE IF NOT EXISTS learning_record (
  id                      BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '学习记录ID',
  user_id                BIGINT NOT NULL COMMENT '用户ID',
  card_id                BIGINT NOT NULL COMMENT '卡片ID',
  chapter_id             BIGINT DEFAULT NULL COMMENT '章节ID(冗余, 便于统计)',
  status                 VARCHAR(16) NOT NULL DEFAULT 'LEARNING' COMMENT '状态:LEARNING/DONE',
  accumulated_duration_sec INT NOT NULL DEFAULT 0 COMMENT '累计学习时长(秒)',
  required_duration_sec  INT NOT NULL DEFAULT 15 COMMENT '要求时长(秒)',
  started_at             DATETIME DEFAULT NULL COMMENT '首次开始时间',
  completed_at           DATETIME DEFAULT NULL COMMENT '完成时间',
  created_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_lr_user_card (user_id, card_id),
  KEY idx_lr_user (user_id),
  KEY idx_lr_chapter (chapter_id),
  KEY idx_lr_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习记录(按用户-卡片)';

-- ============================================================
-- Step 4: 权限码种子（chapter:* 管理 + learning:* 学习/进度）
--          挂载到 /cards 菜单（与 card:*/knowledge:* 一致）
-- ============================================================
INSERT IGNORE INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT v.code, v.name, 'BUTTON', sm.id, v.sort, 1, NOW(), NOW()
FROM (
  SELECT 'chapter:list'   AS code, '章节列表' AS name, 10 AS sort UNION ALL
  SELECT 'chapter:add',    '章节新增', 11 UNION ALL
  SELECT 'chapter:update', '章节编辑', 12 UNION ALL
  SELECT 'chapter:delete', '章节删除', 13 UNION ALL
  SELECT 'learning:study',   '学习打卡', 14 UNION ALL
  SELECT 'learning:progress','学习进度', 15
) v
JOIN sys_menu sm ON sm.menu_path = '/cards'
WHERE NOT EXISTS (SELECT 1 FROM permission p2 WHERE p2.code = v.code);

-- ============================================================
-- Step 5: 授权
--   chapter:* 仅授予 super-admin（章节为管理操作）
--   learning:study / learning:progress 授予全部角色（学习是核心场景，学员必须能学与看进度）
-- ============================================================
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN ('chapter:list','chapter:add','chapter:update','chapter:delete');

INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE p.code IN ('learning:study','learning:progress');

-- ============================================================
-- 完成
-- ============================================================
SELECT 'V10 chapter+learning migration completed successfully' AS result;
