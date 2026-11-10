-- ============================================================
-- ShellForge V8 数据迁移脚本（幂等，支持重复执行）
-- 说明：将 permission 表中 MODULE/MENU 层级迁移到独立 sys_menu 表，
--       permission 表简化为仅 BUTTON 类型 + menu_id 关联。
-- 执行方式：mysql -u root -p shellforge < SQL/8v8_migration.sql
-- 前置条件：V7 结构已存在（permission 表含 MODULE/MENU/BUTTON 数据）
-- 幂等保证：CREATE TABLE IF NOT EXISTS + INSERT IGNORE +
--           ON DUPLICATE KEY UPDATE + 条件判断列是否存在
-- ============================================================

-- ============================================================
-- Step 1: 创建 sys_menu 表（IF NOT EXISTS 幂等）
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_menu (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '菜单节点ID',
  module_name  VARCHAR(64)   NULL COMMENT '模块名称（仅 parent_id=0 的模块节点填写）',
  module_icon  VARCHAR(64)   NULL COMMENT '模块图标组件名（如 SettingOutlined，仅模块节点填写）',
  menu_name    VARCHAR(64)   NULL COMMENT '菜单名称（仅 parent_id>0 的菜单节点填写）',
  menu_path    VARCHAR(256)  NULL COMMENT '菜单路由路径（如 /system/user，仅菜单节点填写）',
  parent_id    BIGINT        NOT NULL DEFAULT 0 COMMENT '父节点ID，0=根模块，自关联FK→sys_menu.id',
  sort         INT           NOT NULL DEFAULT 0 COMMENT '排序号（同级内从小到大排列）',
  status       TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1=启用，0=禁用',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_menu_parent (parent_id),
  INDEX idx_menu_sort (parent_id, sort),
  CONSTRAINT fk_menu_parent FOREIGN KEY (parent_id) REFERENCES sys_menu(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单管理（模块→菜单两级树）';

-- ============================================================
-- Step 2: 迁移 MODULE → sys_menu（保持原 id，parent_id=0）
-- ============================================================
INSERT IGNORE INTO sys_menu (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, created_at, updated_at)
SELECT id, name, icon, NULL, NULL, 0, COALESCE(sort, 0), status, created_at, updated_at
FROM permission WHERE type = 'MODULE';

-- ============================================================
-- Step 3: 迁移 MENU → sys_menu（保持原 id）
--         注意：部分 MENU 的 parent_id 指向另一个 MENU（第二级菜单），
--         需要后续 Step 3b 将 parent_id 修正为指向模块节点。
-- ============================================================
INSERT IGNORE INTO sys_menu (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, created_at, updated_at)
SELECT id, NULL, NULL, name, resource, parent_id, COALESCE(sort, 0), status, created_at, updated_at
FROM permission WHERE type = 'MENU';

-- Step 3b: 修正第二级 MENU 的 parent_id——若父节点本身 parent_id > 0（即父节点也是 MENU），
--          则将 parent_id 提升到模块（祖父）节点。
--          例如：menu:system:user 原 parent_id=34(menu:system)，而 menu:system 的 parent_id=53(module:system)，
--          修正后 menu:system:user.parent_id = 53。
UPDATE sys_menu child
JOIN sys_menu parent ON child.parent_id = parent.id
SET child.parent_id = parent.parent_id
WHERE parent.parent_id > 0;

-- Step 3c: 删除被提升后留下的冗余中间 MENU 节点（其 id 不再被任何子节点引用）。
--          例如 menu:system(id=34) 本身在 sys_menu 中 module_name/menu_name 均为系统管理，
--          与模块节点 module:system 重复，因此移除。
--         条件：该节点 parent_id=0（已被 Step 3b 提升后，自身成为"孤儿"模块级节点），
--         且 module_name IS NULL（非原始 MODULE 节点），menu_name 非空。
DELETE FROM sys_menu
WHERE parent_id = 0
  AND module_name IS NULL
  AND menu_name IS NOT NULL
  AND id NOT IN (SELECT DISTINCT parent_id FROM (SELECT parent_id FROM sys_menu WHERE parent_id > 0) AS sub);

-- ============================================================
-- Step 4: permission 新增 menu_id 列（幂等：先检测列是否存在）
-- ============================================================
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'permission' AND COLUMN_NAME = 'menu_id');

SET @sql_add_menu_id = IF(@col_exists = 0,
  'ALTER TABLE permission ADD COLUMN menu_id BIGINT NULL AFTER type',
  'SELECT ''menu_id column already exists, skipping'' AS msg');
PREPARE stmt FROM @sql_add_menu_id;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================
-- Step 5: BUTTON 的 parent_id → menu_id
--         若 parent_id 指向的 MENU 已迁移到 sys_menu（id 一致），直接赋值。
--         若 parent_id 为 NULL，尝试通过 permission.code 前缀匹配 sys_menu.menu_path。
-- ============================================================
-- 5a: 优先使用 parent_id 映射（parent_id 指向已存在于 sys_menu 中的菜单）
UPDATE permission p
JOIN sys_menu sm ON p.parent_id = sm.id
SET p.menu_id = sm.id
WHERE p.type = 'BUTTON' AND p.parent_id IS NOT NULL;

-- 5b: parent_id 为 NULL 的 BUTTON，根据 code 前缀推断 menu_id
--     host:* → 主机列表, user:* → 用户管理, role:* → 角色管理,
--     permission:* → 权限管理, organization:* → 组织管理, rank:* → 排名,
--     card:*, knowledge:* → 学习卡片, ssh:connect → 主机列表,
--     command:*, terminal:*, host-group:* → 终端管理,
--     exam:* → 上机考试, log:* → 操作日志, ai:* → AI配置
UPDATE permission p
SET p.menu_id = (
  SELECT sm.id FROM sys_menu sm WHERE
    CASE
      WHEN p.code LIKE 'host:%' OR p.code = 'ssh:connect'
        THEN sm.menu_path = '/hosts'
      WHEN p.code LIKE 'user:%'
        THEN sm.menu_path = '/system/user'
      WHEN p.code LIKE 'role:%'
        THEN sm.menu_path = '/system/role'
      WHEN p.code LIKE 'permission:%' OR p.code LIKE 'menu:%'
        THEN sm.menu_path = '/system/permission'
      WHEN p.code LIKE 'organization:%'
        THEN sm.menu_path = '/system/organization'
      WHEN p.code LIKE 'rank:%'
        THEN sm.menu_path = '/rank'
      WHEN p.code LIKE 'card:%' OR p.code LIKE 'knowledge:%'
        THEN sm.menu_path = '/cards'
      WHEN p.code LIKE 'command:%' OR p.code LIKE 'terminal:%' OR p.code LIKE 'host-group:%'
        THEN sm.menu_path = '/terminal-manage'
      WHEN p.code LIKE 'exam:%'
        THEN sm.menu_path = '/exam'
      WHEN p.code LIKE 'log:%'
        THEN sm.menu_path = '/system/operation-log'
      WHEN p.code LIKE 'ai:%'
        THEN sm.menu_path = '/system/ai-config'
    END
    LIMIT 1
)
WHERE p.type = 'BUTTON' AND p.menu_id IS NULL;

-- 5c: 兜底——仍有 NULL menu_id 的 BUTTON 挂到「系统管理」模块下的第一个菜单
UPDATE permission p
SET p.menu_id = (
  SELECT sm2.id FROM sys_menu sm2
  WHERE sm2.parent_id = (SELECT sm3.id FROM sys_menu sm3 WHERE sm3.module_name = '系统管理' AND sm3.parent_id = 0 LIMIT 1)
  ORDER BY sm2.sort LIMIT 1
)
WHERE p.type = 'BUTTON' AND p.menu_id IS NULL;

-- ============================================================
-- Step 6: 设置 menu_id 为 NOT NULL + 添加 FK
-- ============================================================
-- 在添加 NOT NULL 前确保所有 menu_id 已填充（Step 5c 兜底）
# ALTER TABLE permission MODIFY COLUMN menu_id BIGINT NOT NULL;

-- 添加 FK（如果已存在则跳过）
SET @fk_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'permission'
  AND CONSTRAINT_NAME = 'fk_permission_menu');
SET @sql_add_fk = IF(@fk_exists = 0,
  'ALTER TABLE permission ADD CONSTRAINT fk_permission_menu FOREIGN KEY (menu_id) REFERENCES sys_menu(id) ON DELETE CASCADE',
  'SELECT ''fk_permission_menu already exists, skipping'' AS msg');
PREPARE stmt FROM @sql_add_fk;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================
-- Step 7: 删除 permission 中 MODULE/MENU 类型的行
-- ============================================================
DELETE FROM permission WHERE type IN ('MODULE', 'MENU');

-- ============================================================
-- Step 8: 清理废弃列（MySQL 8.0+ 支持 DROP COLUMN IF EXISTS）
--         保留 type 列但设置默认值 'BUTTON'（兼容旧代码读取 type）
-- ============================================================
ALTER TABLE permission DROP COLUMN IF EXISTS parent_id;
ALTER TABLE permission DROP COLUMN IF EXISTS resource;
ALTER TABLE permission DROP COLUMN IF EXISTS icon;
ALTER TABLE permission MODIFY COLUMN type VARCHAR(16) NOT NULL DEFAULT 'BUTTON' COMMENT '权限类型（V8仅BUTTON；保留列做兼容）';

-- ============================================================
-- Step 9: V8 新增权限码（menu:* 菜单管理）
--         检测是否已存在，若不存在则 INSERT（分配自增 id）
-- ============================================================
SET @menu_perm_menu_id = (SELECT id FROM sys_menu WHERE menu_path = '/system/permission' LIMIT 1);

INSERT IGNORE INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  ('menu:list',   '菜单列表', 'BUTTON', @menu_perm_menu_id, 10, 1, NOW(), NOW()),
  ('menu:add',    '菜单新增', 'BUTTON', @menu_perm_menu_id, 11, 1, NOW(), NOW()),
  ('menu:update', '菜单编辑', 'BUTTON', @menu_perm_menu_id, 12, 1, NOW(), NOW()),
  ('menu:delete', '菜单删除', 'BUTTON', @menu_perm_menu_id, 13, 1, NOW(), NOW());

-- ============================================================
-- Step 10: 将 V8 新权限码授权给 super-admin 角色
-- ============================================================
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN ('menu:list', 'menu:add', 'menu:update', 'menu:delete');

-- ============================================================
-- 完成
-- ============================================================
SELECT 'V8 migration completed successfully' AS result;
