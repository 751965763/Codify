-- ShellForge V4 增量迁移脚本（已存在库使用，新库请直接用 1create_table.sql）
-- 说明：
--   1) 本脚本对“已存在 V3 数据的库”幂等执行：新表 IF NOT EXISTS；host.group_id 仅在缺失时追加；
--      权限 MODULE 根节点、V4 按钮码、菜单重挂父子均以 code 唯一键 / INSERT IGNORE 保证可重复执行。
--   2) 运行前建议备份数据库；建议在应用启动（DataInitializer 仅对空库生效）之外单独执行本脚本完成旧库升级。
--   3) 时间基线固定，保证种子可重复。
--   4) 角色-权限授予使用子查询关联 super-admin，INSERT IGNORE 保证幂等。

SET @seed_time = '2025-01-01 00:00:00';
SET @db = DATABASE();

-- ---------------- 1. V4 新表（幂等） ----------------
CREATE TABLE IF NOT EXISTS quick_command_group (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '快速命令分组ID',
  name        VARCHAR(128)  NOT NULL COMMENT '分组名称（本模块内唯一）',
  description VARCHAR(255)  DEFAULT NULL COMMENT '描述',
  sort        INT           DEFAULT NULL COMMENT '排序',
  status      TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at  DATETIME      NOT NULL COMMENT '创建时间',
  updated_at  DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_qcg_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='快速命令分组（扁平，与主机分组独立）';

CREATE TABLE IF NOT EXISTS quick_command (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '快速命令ID',
  group_id   BIGINT       NOT NULL COMMENT '所属分组ID（FK→quick_command_group）',
  name       VARCHAR(128) NOT NULL COMMENT '命令名称',
  content    TEXT         NOT NULL COMMENT '命令内容（可多行）',
  sort       INT          DEFAULT NULL COMMENT '排序',
  status     TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at DATETIME     NOT NULL COMMENT '创建时间',
  updated_at DATETIME     NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_qc_group_name (group_id, name),
  KEY idx_qc_group (group_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='快速命令';

CREATE TABLE IF NOT EXISTS host_group (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主机分组ID',
  name        VARCHAR(128) NOT NULL COMMENT '分组名称',
  description VARCHAR(255) DEFAULT NULL COMMENT '描述',
  parent_id   BIGINT       DEFAULT NULL COMMENT '父级分组ID（自关联，可多级）',
  sort        INT          DEFAULT NULL COMMENT '排序',
  status      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at  DATETIME     NOT NULL COMMENT '创建时间',
  updated_at  DATETIME     NOT NULL COMMENT '更新时间',
  KEY idx_hg_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主机分组（树形自关联）';

-- ---------------- 2. host.group_id（仅缺失时追加） ----------------
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = @db AND table_name = 'host' AND column_name = 'group_id'
);
SET @add_group_sql = IF(
  @col_exists = 0,
  'ALTER TABLE host ADD COLUMN group_id BIGINT DEFAULT NULL COMMENT ''所属主机分组ID（可空=未分组）'' AFTER enabled',
  'SELECT 1'
);
PREPARE stmt_add_group FROM @add_group_sql;
EXECUTE stmt_add_group;
DEALLOCATE PREPARE stmt_add_group;

SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.statistics
  WHERE table_schema = @db AND table_name = 'host' AND index_name = 'idx_host_group'
);
SET @add_idx_sql = IF(
  @idx_exists = 0,
  'ALTER TABLE host ADD KEY idx_host_group (group_id)',
  'SELECT 1'
);
PREPARE stmt_add_idx FROM @add_idx_sql;
EXECUTE stmt_add_idx;
DEALLOCATE PREPARE stmt_add_idx;

-- ---------------- 3. 权限类型注释更新（仅更新注释，不改列定义） ----------------
-- 原注释 '类型：MENU/BUTTON/API' → '类型：MODULE/MENU/BUTTON/API'
ALTER TABLE permission MODIFY COLUMN type VARCHAR(16) NOT NULL COMMENT '类型：MODULE/MENU/BUTTON/API';

-- ---------------- 4. 注入 MODULE 根节点（幂等，依赖 code 唯一） ----------------
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  ('module:host',    '主机管理',   'MODULE', '/hosts',          NULL, 10, 'lucide:server',    1, @seed_time, @seed_time),
  ('module:system',  '系统管理',   'MODULE', '/system',         NULL, 30, 'lucide:settings', 1, @seed_time, @seed_time),
  ('module:card',    '学习卡片',   'MODULE', '/cards',          NULL, 50, 'lucide:book-open',1, @seed_time, @seed_time),
  ('module:rank',    '排名',       'MODULE', '/rank',           NULL, 40, 'lucide:trophy',    1, @seed_time, @seed_time),
  ('module:terminal', '终端管理',  'MODULE', '/terminal-manage', NULL, 12, 'lucide:terminal', 1, @seed_time, @seed_time);

-- ---------------- 5. 重挂现有 MENU 到对应 MODULE（按 code 反查 id） ----------------
-- 通过用户变量避免 “You can't specify target table for update in FROM clause”。
SET @mid_host    = (SELECT id FROM permission WHERE code = 'module:host');
SET @mid_system  = (SELECT id FROM permission WHERE code = 'module:system');
SET @mid_card    = (SELECT id FROM permission WHERE code = 'module:card');
SET @mid_rank    = (SELECT id FROM permission WHERE code = 'module:rank');
SET @mid_term    = (SELECT id FROM permission WHERE code = 'module:terminal');

UPDATE permission SET parent_id = @mid_host   WHERE code = 'menu:host';
UPDATE permission SET parent_id = @mid_system WHERE code = 'menu:system';
UPDATE permission SET parent_id = @mid_card   WHERE code = 'menu:cards';
UPDATE permission SET parent_id = @mid_rank   WHERE code = 'menu:rank';
-- menu:system:* 已挂 menu:system，无需调整

-- ---------------- 6. 注入 V4 按钮码（含通配码，幂等） ----------------
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  ('command:list',          'command:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:add',           'command:add',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:update',        'command:update',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:delete',        'command:delete',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:export',        'command:export',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:group:list',    'command:group:list',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:group:add',     'command:group:add',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:group:update',  'command:group:update',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:group:delete',  'command:group:delete',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('host-group:list',       'host-group:list',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('host-group:add',        'host-group:add',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('host-group:update',     'host-group:update',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('host-group:delete',     'host-group:delete',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('terminal:list',         'terminal:list',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('terminal:create',       'terminal:create',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:*',             'command:*',             'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('command:group:*',       'command:group:*',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('host-group:*',          'host-group:*',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('terminal:*',            'terminal:*',            'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- ---------------- 7. 授予 super-admin 全部 V4 新码（幂等） ----------------
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN (
    'command:list','command:add','command:update','command:delete','command:export',
    'command:group:list','command:group:add','command:group:update','command:group:delete',
    'host-group:list','host-group:add','host-group:update','host-group:delete',
    'terminal:list','terminal:create',
    'command:*','command:group:*','host-group:*','terminal:*'
  );
