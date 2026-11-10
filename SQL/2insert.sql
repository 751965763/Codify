-- ShellForge 种子数据（可读备份 / 迁移脚本，方案 A 下 Docker 不自动执行）。
-- 说明：
--   1) 本文件仅作离线备份与手工迁移使用；运行时种子由 DataInitializer 注入（幂等）。
--   2) 所有 INSERT 使用 INSERT IGNORE，重复执行安全（依赖 permission.code / role.code / uk_* 唯一键）。
--   3) 权限码、菜单、超级管理员（admin / admin123）与 DataInitializer 保持一致口径。
--   4) V4 增量：新增 5 个 MODULE 根节点（id 52~56），将原有 MENU 重挂到对应 MODULE，
--      并注入 V4 按钮码（command:*/host-group:*/terminal:* 等），全部授予 super-admin。
--   5) admin 密码为 BCrypt 哈希（与 org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
--      默认 strength=10、$2a$ 前缀对 "admin123" 编码结果一致），可直接用于登录验证。

-- 固定时间基线，保证种子可重复
SET @seed_time = '2025-01-01 00:00:00';

-- ---------------- 按钮权限码（V3 既有，id 1~32） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (1,  'host:list',          'host:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (2,  'host:add',           'host:add',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (3,  'host:update',        'host:update',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (4,  'host:delete',        'host:delete',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (5,  'user:list',          'user:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (6,  'user:add',           'user:add',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (7,  'user:update',        'user:update',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (8,  'user:delete',        'user:delete',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (9,  'user:assign',        'user:assign',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (10, 'role:list',          'role:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (11, 'role:add',           'role:add',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (12, 'role:update',        'role:update',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (13, 'role:delete',        'role:delete',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (14, 'role:assign',        'role:assign',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (15, 'permission:list',    'permission:list',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (16, 'permission:add',     'permission:add',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (17, 'permission:update',  'permission:update',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (18, 'permission:delete',  'permission:delete',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (19, 'rank:list',          'rank:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (20, 'card:list',          'card:list',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (21, 'card:add',           'card:add',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (22, 'card:update',        'card:update',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (23, 'card:delete',        'card:delete',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (24, 'knowledge:list',     'knowledge:list',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (25, 'knowledge:add',      'knowledge:add',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (26, 'knowledge:update',   'knowledge:update',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (27, 'knowledge:delete',   'knowledge:delete',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (28, 'ssh:connect',        'ssh:connect',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (29, 'organization:list',   'organization:list',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (30, 'organization:add',    'organization:add',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (31, 'organization:update', 'organization:update', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (32, 'organization:delete', 'organization:delete', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- ---------------- MODULE 根节点（V4 新增，id 52~56） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (52, 'module:host',    '主机管理', 'MODULE', '/hosts',          NULL, 10, 'lucide:server',    1, @seed_time, @seed_time),
  (53, 'module:system',  '系统管理', 'MODULE', '/system',         NULL, 30, 'lucide:settings', 1, @seed_time, @seed_time),
  (54, 'module:card',    '学习卡片', 'MODULE', '/cards',          NULL, 50, 'lucide:book-open',1, @seed_time, @seed_time),
  (55, 'module:rank',    '排名',     'MODULE', '/rank',           NULL, 40, 'lucide:trophy',    1, @seed_time, @seed_time),
  (56, 'module:terminal','终端管理', 'MODULE', '/terminal-manage',NULL, 12, 'lucide:terminal', 1, @seed_time, @seed_time);

-- ---------------- 菜单权限（含父子层级，id 33~40，V4 重挂到 MODULE） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (33, 'menu:host',                '主机列表',   'MENU', '/hosts',            52, 10, 'lucide:server',    1, @seed_time, @seed_time),
  (34, 'menu:system',              '系统管理',   'MENU', '/system',           53, 30, 'lucide:settings', 1, @seed_time, @seed_time),
  (35, 'menu:system:user',         '用户管理',   'MENU', '/system/user',      34, 31, 'lucide:users',     1, @seed_time, @seed_time),
  (36, 'menu:system:role',         '角色管理',   'MENU', '/system/role',      34, 32, 'lucide:user-cog',  1, @seed_time, @seed_time),
  (37, 'menu:system:permission',   '权限管理',   'MENU', '/system/permission', 34, 33, 'lucide:shield',    1, @seed_time, @seed_time),
  (38, 'menu:system:organization', '组织管理',   'MENU', '/system/organization', 34, 34, 'lucide:building', 1, @seed_time, @seed_time),
  (39, 'menu:rank',                '排名',       'MENU', '/rank',             55, 40, 'lucide:trophy',    1, @seed_time, @seed_time),
  (40, 'menu:cards',               '学习卡片',   'MENU', '/cards',            54, 50, 'lucide:book-open', 1, @seed_time, @seed_time);

-- ---------------- V4 按钮码（id 57~75） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (57, 'command:list',         'command:list',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (58, 'command:add',          'command:add',          'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (59, 'command:update',       'command:update',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (60, 'command:delete',       'command:delete',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (61, 'command:export',       'command:export',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (62, 'command:group:list',   'command:group:list',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (63, 'command:group:add',    'command:group:add',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (64, 'command:group:update', 'command:group:update', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (65, 'command:group:delete', 'command:group:delete', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (66, 'host-group:list',      'host-group:list',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (67, 'host-group:add',       'host-group:add',       'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (68, 'host-group:update',    'host-group:update',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (69, 'host-group:delete',    'host-group:delete',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (70, 'terminal:list',        'terminal:list',        'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (71, 'terminal:create',      'terminal:create',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (72, 'command:*',            'command:*',            'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (73, 'command:group:*',      'command:group:*',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (74, 'host-group:*',         'host-group:*',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (75, 'terminal:*',           'terminal:*',           'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- ---------------- 超级管理员角色（id 1） ----------------
INSERT IGNORE INTO role (id, name, code, description, status, created_at, updated_at) VALUES
  (1, '超级管理员', 'super-admin', '系统内置超级管理员，拥有全部权限', 1, @seed_time, @seed_time);

-- ---------------- 角色-权限关联（super-admin 拥有全部权限码 1~75） ----------------
INSERT IGNORE INTO role_permission (role_id, permission_id) VALUES
  (1,1),(1,2),(1,3),(1,4),(1,5),(1,6),(1,7),(1,8),(1,9),(1,10),
  (1,11),(1,12),(1,13),(1,14),(1,15),(1,16),(1,17),(1,18),(1,19),(1,20),
  (1,21),(1,22),(1,23),(1,24),(1,25),(1,26),(1,27),(1,28),(1,29),(1,30),
  (1,31),(1,32),
  (1,52),(1,53),(1,54),(1,55),(1,56),
  (1,33),(1,34),(1,35),(1,36),(1,37),(1,38),(1,39),(1,40),
  (1,57),(1,58),(1,59),(1,60),(1,61),(1,62),(1,63),(1,64),(1,65),
  (1,66),(1,67),(1,68),(1,69),(1,70),(1,71),(1,72),(1,73),(1,74),(1,75);

-- ---------------- 内置管理员账号（admin / admin123） ----------------
INSERT IGNORE INTO `user` (id, username, nickname, password_enc, status, email, phone, last_login_time, login_fail_count, created_at, updated_at, created_by, org_id) VALUES
  (1, 'admin', '管理员', '$2a$10$NipscQ2WNV8F1FMi0t93tOTbC/dY.ne433MZTRKewc8wmgmWJsTum', 1, NULL, NULL, NULL, 0, @seed_time, @seed_time, NULL, NULL);

-- ---------------- 用户-角色关联（admin 绑定 super-admin） ----------------
INSERT IGNORE INTO user_role (user_id, role_id) VALUES
  (1, 1);

-- ---------------- V3 增量：前端专用按钮码（导出 / 启用禁用 / 刷新，id 41~51） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (41, 'host:export',         '主机导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (42, 'user:export',         '用户导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (43, 'role:export',         '角色导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (44, 'permission:export',   '权限导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (45, 'organization:export', '组织导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (46, 'card:export',         '学习卡片导出', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (47, 'knowledge:export',    '知识点导出',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (48, 'rank:export',         '排名导出',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (49, 'user:enable',         '启用用户',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (50, 'user:disable',        '禁用用户',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (51, 'rank:refresh',        '刷新排名',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

INSERT IGNORE INTO role_permission (role_id, permission_id) VALUES
  (1, 41), (1, 42), (1, 43), (1, 44), (1, 45), (1, 46),
  (1, 47), (1, 48), (1, 49), (1, 50), (1, 51);

-- ---------------- V5 按钮码（id 76~86） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (76, 'exam:question:list',    'exam:question:list',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (77, 'exam:question:add',     'exam:question:add',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (78, 'exam:question:update',  'exam:question:update',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (79, 'exam:question:delete',  'exam:question:delete',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (80, 'exam:question:online',  'exam:question:online',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (81, 'exam:question:offline', 'exam:question:offline', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (82, 'exam:list',             'exam:list',             'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (83, 'exam:practice',         'exam:practice',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (84, 'exam:grade',            'exam:grade',            'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (85, 'exam:record:list',      'exam:record:list',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (86, 'exam:record:listAll',   'exam:record:listAll',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

INSERT IGNORE INTO role_permission (role_id, permission_id) VALUES
  (1, 76), (1, 77), (1, 78), (1, 79), (1, 80),
  (1, 81), (1, 82), (1, 83), (1, 84), (1, 85), (1, 86);

-- ---------------- V6 按钮码（id 87~89） ----------------
INSERT IGNORE INTO permission (id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  (87, 'log:list',   'log:list',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (88, 'log:delete', 'log:delete', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  (89, 'log:export', 'log:export', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

INSERT IGNORE INTO role_permission (role_id, permission_id) VALUES
  (1, 87), (1, 88), (1, 89);
