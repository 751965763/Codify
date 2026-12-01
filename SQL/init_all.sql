-- ============================================================
-- Codify 统一初始化脚本 V9
-- 说明：本脚本合并了原 1create_table.sql / 2insert.sql / 3v4_migration.sql /
--       4v5_migration.sql / 5v6_migration.sql / 6_fix_multitenancy.sql +
--       7v7_migration.sql + DataInitializer 中的权限码定义，一键完成建表 +
--       权限注入 + admin 授权。
--
-- V9 变更：
--   - 移除所有表 id 的 AUTO_INCREMENT（改用 MyBatis-Plus ASSIGN_ID 雪花算法）
--   - sys_operation_log 新增 username 冗余列（避免每次查询联表）
--   - sys_ai_config 新增 timeout_seconds 列（API 请求超时可配置）
--
-- V8 变更：
--   - 新增 sys_menu 表（模块→菜单两级自关联树）
--   - permission 表简化：仅 BUTTON 类型，新增 menu_id（FK→sys_menu.id）
--   - MODULE/MENU 数据迁移至 sys_menu
--   - 新增 menu:* 权限码（menu:list / menu:add / menu:update / menu:delete）
--
-- 幂等保证：CREATE TABLE IF NOT EXISTS + INSERT IGNORE INTO（依赖主键/唯一索引去重）
-- 执行方式：mysql -u root -p codify < SQL/init_all.sql
-- 重复执行安全：不会产生错误或重复数据
--
-- 旧 SQL 文件（1~7）保留在 SQL/ 目录下作为历史参考。
-- 已存在 V7 库请先执行 SQL/8v8_migration.sql 迁移。
-- ============================================================

SET @seed_time = '2025-01-01 00:00:00';

-- ============================================================
-- Part 1: 建表（全量表结构，IF NOT EXISTS 幂等）
-- ============================================================

-- 1.1 host（SSH主机，含 V4 group_id + V6 user_id）
CREATE TABLE IF NOT EXISTS host (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主机ID',
  name          VARCHAR(128)  DEFAULT NULL COMMENT '主机名称',
  ip            VARCHAR(64)   NOT NULL COMMENT '主机IP',
  port          INT           NOT NULL DEFAULT 22 COMMENT 'SSH端口',
  username      VARCHAR(128)  NOT NULL COMMENT '登录用户名',
  auth_type     VARCHAR(16)   NOT NULL COMMENT '认证方式：PASSWORD/KEY',
  password_enc  VARCHAR(512)  DEFAULT NULL COMMENT '加密后的登录密码',
  private_key_enc TEXT        DEFAULT NULL COMMENT '加密后的私钥',
  passphrase_enc VARCHAR(512) DEFAULT NULL COMMENT '加密后的私钥口令',
  enabled       TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否启用：1启用 0禁用',
  group_id      BIGINT        DEFAULT NULL COMMENT '所属主机分组ID（可空=未分组）',
  user_id       BIGINT        DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_host_ip_port_user (ip, port, username),
  KEY idx_host_group (group_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SSH主机';

-- 1.2 user（注意：user 为 MySQL 保留字，建表名使用反引号转义）
CREATE TABLE IF NOT EXISTS `user` (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
  username      VARCHAR(64)   NOT NULL COMMENT '登录用户名',
  nickname      VARCHAR(64)   DEFAULT NULL COMMENT '昵称',
  password_enc  VARCHAR(512)  DEFAULT NULL COMMENT 'BCrypt加密后的密码',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  email         VARCHAR(128)  DEFAULT NULL COMMENT '邮箱',
  phone         VARCHAR(32)   DEFAULT NULL COMMENT '手机号',
  last_login_time DATETIME    DEFAULT NULL COMMENT '最后登录时间',
  login_fail_count INT        DEFAULT 0 COMMENT '连续登录失败次数',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  created_by    BIGINT        DEFAULT NULL COMMENT '创建人ID',
  org_id        BIGINT        DEFAULT NULL COMMENT '所属组织ID（软关联 organization.id，允许为空）',
  UNIQUE KEY uk_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';

-- 1.3 role
CREATE TABLE IF NOT EXISTS role (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '角色ID',
  name          VARCHAR(64)   NOT NULL COMMENT '角色名称',
  code          VARCHAR(64)   NOT NULL COMMENT '角色编码（唯一）',
  description   VARCHAR(255)  DEFAULT NULL COMMENT '角色描述',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

-- 1.4 sys_menu（V8 新增，模块→菜单两级自关联树）
CREATE TABLE IF NOT EXISTS sys_menu (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '菜单节点ID',
  module_name  VARCHAR(64)   NULL COMMENT '模块名称（仅 parent_id=0 的模块节点填写）',
  module_icon  VARCHAR(64)   NULL COMMENT '模块图标组件名（如 SettingOutlined，仅模块节点填写）',
  menu_name    VARCHAR(64)   NULL COMMENT '菜单名称（仅 parent_id>0 的菜单节点填写）',
  menu_path    VARCHAR(256)  NULL COMMENT '菜单路由路径（如 /system/user，仅菜单节点填写）',
  parent_id    BIGINT        NULL DEFAULT NULL COMMENT '父节点ID，NULL=根模块，自关联FK→sys_menu.id',
  sort         INT           NOT NULL DEFAULT 0 COMMENT '排序号（同级内从小到大排列）',
  status       TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1=启用，0=禁用',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_menu_parent (parent_id),
  INDEX idx_menu_sort (parent_id, sort),
  CONSTRAINT fk_menu_parent FOREIGN KEY (parent_id) REFERENCES sys_menu(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单管理（模块→菜单两级树）';

-- 1.5 permission（V8 简化：仅 BUTTON 类型 + menu_id FK→sys_menu.id）
CREATE TABLE IF NOT EXISTS permission (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '权限ID',
  code          VARCHAR(128)  NOT NULL COMMENT '权限码（唯一，如 user:list / menu:list）',
  name          VARCHAR(64)   NOT NULL COMMENT '权限名称',
  type          VARCHAR(16)   NOT NULL DEFAULT 'BUTTON' COMMENT '权限类型（V8仅BUTTON；保留列做兼容）',
  menu_id       BIGINT        NOT NULL COMMENT '所属菜单ID（FK→sys_menu.id）',
  sort          INT           DEFAULT 0 COMMENT '排序',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_permission_code (code),
  INDEX idx_permission_menu (menu_id),
  CONSTRAINT fk_permission_menu FOREIGN KEY (menu_id) REFERENCES sys_menu(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限（按钮操作，V8仅BUTTON类型）';

-- 1.6 user_role

CREATE TABLE IF NOT EXISTS user_role (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户-角色关联ID',
  user_id       BIGINT        NOT NULL COMMENT '用户ID',
  role_id       BIGINT        NOT NULL COMMENT '角色ID',
  UNIQUE KEY uk_user_role (user_id, role_id),
  KEY idx_user_role_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联';

-- 1.7 role_permission
CREATE TABLE IF NOT EXISTS role_permission (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '角色-权限关联ID',
  role_id       BIGINT        NOT NULL COMMENT '角色ID',
  permission_id BIGINT        NOT NULL COMMENT '权限ID',
  UNIQUE KEY uk_role_perm (role_id, permission_id),
  KEY idx_rp_perm (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限关联';

-- 1.8 practice_session
CREATE TABLE IF NOT EXISTS practice_session (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '练习会话ID',
  user_id       BIGINT        NOT NULL COMMENT '用户ID',
  host_id       BIGINT        DEFAULT NULL COMMENT '关联主机ID',
  start_time    DATETIME      NOT NULL COMMENT '开始时间',
  end_time      DATETIME      DEFAULT NULL COMMENT '结束时间',
  duration_sec  INT           DEFAULT NULL COMMENT '时长（秒）',
  command_count INT           DEFAULT 0 COMMENT '命令数',
  score         INT           DEFAULT NULL COMMENT '评分',
  status        VARCHAR(16)   NOT NULL COMMENT '状态：ONGOING/SCORED',
  rule_version  VARCHAR(32)   DEFAULT NULL COMMENT '评分规则版本',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  KEY idx_ps_user (user_id),
  KEY idx_ps_host (host_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习会话';

-- 1.9 practice_command
CREATE TABLE IF NOT EXISTS practice_command (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '练习命令ID',
  session_id    BIGINT        NOT NULL COMMENT '会话ID',
  seq           INT           NOT NULL COMMENT '命令序号',
  content       TEXT          DEFAULT NULL COMMENT '命令内容',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  KEY idx_pc_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习命令';

-- 1.10 learning_card
CREATE TABLE IF NOT EXISTS learning_card (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '学习卡片ID',
  title         VARCHAR(255)  NOT NULL COMMENT '标题',
  content       TEXT          NOT NULL COMMENT '内容',
  difficulty    VARCHAR(16)   NOT NULL COMMENT '难度：EASY/MEDIUM/HARD',
  tags          VARCHAR(512)  DEFAULT NULL COMMENT '标签（逗号分隔）',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_by    BIGINT        DEFAULT NULL COMMENT '创建人ID',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  KEY idx_lc_difficulty (difficulty)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习卡片';

-- 1.11 knowledge_point
CREATE TABLE IF NOT EXISTS knowledge_point (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '知识点ID',
  name          VARCHAR(128)  NOT NULL COMMENT '知识点名称',
  description   VARCHAR(512)  DEFAULT NULL COMMENT '描述',
  category      VARCHAR(64)   DEFAULT NULL COMMENT '分类',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点';

-- 1.12 card_knowledge_point
CREATE TABLE IF NOT EXISTS card_knowledge_point (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '卡片-知识点关联ID',
  card_id               BIGINT NOT NULL COMMENT '卡片ID',
  knowledge_point_id    BIGINT NOT NULL COMMENT '知识点ID',
  UNIQUE KEY uk_card_kp (card_id, knowledge_point_id),
  KEY idx_ckp_kp (knowledge_point_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='卡片-知识点关联';

-- 1.13 organization
CREATE TABLE IF NOT EXISTS organization (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '组织ID',
  name          VARCHAR(128)  NOT NULL COMMENT '组织名称',
  code          VARCHAR(64)   NOT NULL COMMENT '组织编码（唯一）',
  description   VARCHAR(255)  DEFAULT NULL COMMENT '组织描述',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_org_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组织';

-- 1.14 quick_command_group（V4，含 V6 user_id）
CREATE TABLE IF NOT EXISTS quick_command_group (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '快速命令分组ID',
  user_id     BIGINT        DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  name        VARCHAR(128)  NOT NULL COMMENT '分组名称（本模块内唯一）',
  description VARCHAR(255)  DEFAULT NULL COMMENT '描述',
  sort        INT           DEFAULT NULL COMMENT '排序',
  status      TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at  DATETIME      NOT NULL COMMENT '创建时间',
  updated_at  DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_qcg_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='快速命令分组（扁平，与主机分组独立）';

-- 1.15 quick_command（V4）
CREATE TABLE IF NOT EXISTS quick_command (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '快速命令ID',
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

-- 1.16 host_group（V4，含 V6 user_id）
CREATE TABLE IF NOT EXISTS host_group (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主机分组ID',
  user_id     BIGINT        DEFAULT NULL COMMENT '创建者用户ID（多租户隔离）',
  name        VARCHAR(128) NOT NULL COMMENT '分组名称',
  description VARCHAR(255) DEFAULT NULL COMMENT '描述',
  parent_id   BIGINT       DEFAULT NULL COMMENT '父级分组ID（自关联，可多级）',
  sort        INT          DEFAULT NULL COMMENT '排序',
  status      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at  DATETIME     NOT NULL COMMENT '创建时间',
  updated_at  DATETIME     NOT NULL COMMENT '更新时间',
  KEY idx_hg_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主机分组（树形自关联）';

-- 1.17 exam_question（V5，含 V6 visible_scope）
CREATE TABLE IF NOT EXISTS exam_question (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '题目ID',
  title               TEXT         NOT NULL COMMENT '题目要求（支持Markdown，含<!--page-->分页标记）',
  name                VARCHAR(256) NULL     COMMENT '题目名称',
  reference_answer    TEXT         NOT NULL COMMENT '参考答案（JSON格式，含type/version/commands/options）',
  difficulty          VARCHAR(16)  NOT NULL COMMENT '难易程度：EASY/MEDIUM/HARD',
  score               INT          NOT NULL COMMENT '分值（满分，正整数）',
  suggested_duration  INT          NULL     COMMENT '建议练习时长（分钟，非必填）',
  is_online           TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否上线：0=下线 1=上线',
  visible_scope       VARCHAR(16)  NOT NULL DEFAULT 'PUBLIC' COMMENT '可见范围：PUBLIC/ORGANIZATION',
  recommended_group_id BIGINT      NULL     COMMENT '推荐快速命令分组ID（FK→quick_command_group，非必填）',
  created_by          BIGINT       NULL     COMMENT '创建人用户ID',
  created_at          DATETIME     NOT NULL COMMENT '创建时间',
  updated_at          DATETIME     NOT NULL COMMENT '更新时间',
  INDEX idx_eq_online (is_online),
  INDEX idx_eq_difficulty (difficulty)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机题目';

-- 1.18 exam_record（V5，含 V7 ai_score / ai_score_detail）
CREATE TABLE IF NOT EXISTS exam_record (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '记录ID',
  question_id         BIGINT       NOT NULL COMMENT '练习题目ID（FK→exam_question）',
  user_id             BIGINT       NOT NULL COMMENT '练习用户ID（FK→user）',
  host_id             BIGINT       NOT NULL COMMENT '练习所用主机ID（FK→host）',
  practice_session_id BIGINT       NULL     COMMENT '关联的练习会话ID（FK→practice_session，用于命令采集）',
  start_time          DATETIME     NOT NULL COMMENT '开始时间（进入练习页面时创建）',
  end_time            DATETIME     NULL     COMMENT '结束时间（提交评分时填入）',
  duration_sec        INT          NULL     COMMENT '实际练习时长（秒）',
  score               INT          NULL     COMMENT '得分（提交评分后填入，NULL=未评分）',
  score_detail        TEXT         NULL     COMMENT '评分明细（JSON：{matched,total,rate,details:[{expected,actual,match}]}）',
  ai_score            INT          NULL     COMMENT 'AI评分得分（NULL=未进行AI评分）',
  ai_score_detail     TEXT         NULL     COMMENT 'AI评分明细（JSON: {score,maxScore,comment,deductions}）',
  status              VARCHAR(16)  NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态：IN_PROGRESS/SUBMITTED/GRADED/ABANDONED',
  created_at          DATETIME     NOT NULL COMMENT '创建时间',
  updated_at          DATETIME     NOT NULL COMMENT '更新时间',
  INDEX idx_er_user (user_id),
  INDEX idx_er_question (question_id),
  INDEX idx_er_status (status),
  INDEX idx_er_start_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机练习记录';

-- 1.19 sys_operation_log（V6）
CREATE TABLE IF NOT EXISTS sys_operation_log (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
  oper_user         VARCHAR(128)    NOT NULL COMMENT '操作人ID（与 user.id 软关联，非FK）',
  username          VARCHAR(64)     NULL     COMMENT '操作用户名（冗余存储，避免每次查询联表）',
  oper_path         VARCHAR(255)    NOT NULL COMMENT '请求路径（如 /api/hosts）',
  oper_type         VARCHAR(32)     NOT NULL COMMENT '操作类型：QUERY/ADD/UPDATE/DELETE/LOGIN/EXPORT/ONLINE/OFFLINE/OTHER',
  oper_time         DATETIME        NOT NULL COMMENT '操作时间（精确到秒）',
  oper_ip           VARCHAR(64)     NULL     COMMENT '操作IP（支持IPv6）',
  user_agent        VARCHAR(512)    NULL     COMMENT '浏览器User-Agent',
  request_method    VARCHAR(10)     NULL     COMMENT '请求方法：GET/POST/PUT/DELETE',
  response_status   INT             NULL     COMMENT 'HTTP响应状态码（200/400/401/403/500）',
  duration_ms       INT             NULL     COMMENT '接口执行耗时（毫秒）',
  oper_param        TEXT            NULL     COMMENT '请求参数摘要（截断至500字符，敏感字段已脱敏）',
  created_at        DATETIME        NOT NULL COMMENT '记录创建时间',
  INDEX idx_ol_oper_time (oper_time),
  INDEX idx_ol_oper_user (oper_user),
  INDEX idx_ol_username (username),
  INDEX idx_ol_oper_type (oper_type),
  INDEX idx_ol_oper_path (oper_path)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统操作日志（V6新增，append-only，无updated_at）';

-- 1.20 sys_ai_config（V7 新增，系统全局单行配置）
CREATE TABLE IF NOT EXISTS sys_ai_config (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置ID（固定 id=1，应用层保证单行）',
  provider     VARCHAR(64)    NOT NULL COMMENT '大模型提供商标识（openai/hunyuan/ollama/custom）',
  base_url     VARCHAR(512)   NOT NULL COMMENT 'API Base URL',
  api_key_enc  VARCHAR(512)   NOT NULL COMMENT 'API Key（AES-256-GCM 加密存储）',
  model_name      VARCHAR(128)   NOT NULL COMMENT '模型名称（如 gpt-4o/hunyuan-pro/llama3:8b）',
  timeout_seconds INT           DEFAULT 60 COMMENT 'API请求超时秒数(10-300)',
  created_at      DATETIME       NOT NULL COMMENT '创建时间',
  updated_at   DATETIME       NOT NULL COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI配置（系统全局单行配置）';

-- 1.21 exam_question_org（V6，题目-组织关联）
CREATE TABLE IF NOT EXISTS exam_question_org (
    exam_question_id BIGINT NOT NULL,
    org_id           BIGINT NOT NULL,
    PRIMARY KEY (exam_question_id, org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

# CREATE INDEX IF NOT EXISTS idx_exam_question_org_org ON exam_question_org (org_id);

-- ============================================================
-- Part 2: 初始数据（幂等，INSERT IGNORE）

-- 2.1 超级管理员角色
INSERT IGNORE INTO role (id, name, code, description, status, created_at, updated_at) VALUES
  (1, '超级管理员', 'super-admin', '系统内置超级管理员，拥有全部权限', 1, @seed_time, @seed_time);

-- 2.2 内置管理员账号（admin / admin123）
INSERT IGNORE INTO `user` (id, username, nickname, password_enc, status, email, phone, last_login_time, login_fail_count, created_at, updated_at, created_by, org_id) VALUES
  (1, 'admin', '管理员', '$2a$10$NipscQ2WNV8F1FMi0t93tOTbC/dY.ne433MZTRKewc8wmgmWJsTum', 1, NULL, NULL, NULL, 0, @seed_time, @seed_time, NULL, NULL);

-- 2.3 admin 绑定 super-admin
INSERT IGNORE INTO user_role (user_id, role_id) VALUES (1, 1);

-- ============================================================
-- Part 3: 全量权限码（V3~V8 累积，INSERT IGNORE 幂等）
--         V8 变更：模块/菜单迁移到 sys_menu，BUTTON 使用 menu_id
-- ============================================================

-- ============================================================
-- 3.1 sys_menu 模块节点（parent_id=NULL，保持原 permission MODULE 的 id）
--     V10 合并 codify.ts + system.ts 路由，新增「上机练习」模块
--     V18 将作业管理与上机练习合并为「课程活动」
-- ============================================================
INSERT IGNORE INTO sys_menu (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, created_at, updated_at) VALUES
  (52, '主机管理',   'lucide:server',    NULL, NULL, NULL, 13, 1, @seed_time, @seed_time),
  (53, '系统管理',   'lucide:settings',  NULL, NULL, NULL, 30, 1, @seed_time, @seed_time),
  (54, '学习卡片',   'lucide:book-open', NULL, NULL, NULL, 10, 1, @seed_time, @seed_time),
  (55, '排名',       'lucide:trophy',    NULL, NULL, NULL, 11, 1, @seed_time, @seed_time),
  (56, '终端管理',   'lucide:terminal',  NULL, NULL, NULL, 22, 1, @seed_time, @seed_time),
  (60, '课程活动',   'lucide:calendar-check',NULL, NULL, NULL, 4, 1, @seed_time, @seed_time);

-- ============================================================
-- 3.2 sys_menu 菜单节点（parent_id 指向模块节点）
--     V10：路由合并 + 路径对齐 + 新增快速命令/菜单管理/上机练习子节点
-- ============================================================
INSERT IGNORE INTO sys_menu (id, module_name, module_icon, menu_name, menu_path, parent_id, sort, status, created_at, updated_at) VALUES
  -- 主机管理（52）
  (33, NULL, NULL, '主机列表', '/hosts',                 52, 10, 1, @seed_time, @seed_time),
  (64, NULL, NULL, '快速命令', '/hosts/quick-command',    52, 20, 1, @seed_time, @seed_time),
  -- 终端管理（56）
  (57, NULL, NULL, '终端管理', '/terminal-manage',        56, 12, 1, @seed_time, @seed_time),
  -- 课程活动（60）
  (61, NULL, NULL, '上机题目管理','/exam/questions',      60, 20, 1, @seed_time, @seed_time),
  (62, NULL, NULL, '上机练习',     '/exam/list',          60, 30, 1, @seed_time, @seed_time),
  (63, NULL, NULL, '练习记录',     '/exam/records',       60, 50, 1, @seed_time, @seed_time),
  -- 系统管理（53）
  (35, NULL, NULL, '用户管理',     '/system/user',         53, 31, 1, @seed_time, @seed_time),
  (36, NULL, NULL, '角色管理',     '/system/role',         53, 32, 1, @seed_time, @seed_time),
  (37, NULL, NULL, '权限管理',     '/system/permission',   53, 33, 1, @seed_time, @seed_time),
  (38, NULL, NULL, '组织管理',     '/system/organization', 53, 34, 1, @seed_time, @seed_time),
  (58, NULL, NULL, '操作日志',     '/system/operation-log',53, 35, 1, @seed_time, @seed_time),
  (59, NULL, NULL, 'AI配置',       '/system/ai-config',    53, 36, 1, @seed_time, @seed_time),
  (65, NULL, NULL, '菜单管理',     '/system/menu',         53, 37, 1, @seed_time, @seed_time),
  -- 排名（55）
  (39, NULL, NULL, '排名',         '/rank',                55, 40, 1, @seed_time, @seed_time),
  -- 学习卡片（54）
  (40, NULL, NULL, '学习卡片',     '/cards',               54, 50, 1, @seed_time, @seed_time),
  (66, NULL, NULL, '知识点',       '/cards/knowledge-points',54, 60, 1, @seed_time, @seed_time);


-- ============================================================
-- 3.3 BUTTON 权限码（V8：使用 menu_id 替代 parent_id）
--     使用子查询动态查找 menu_id，确保跨环境兼容。
-- ============================================================

-- 辅助变量：各菜单的 sys_menu.id
SET @menu_host        = (SELECT id FROM sys_menu WHERE menu_path = '/hosts'                LIMIT 1);
SET @menu_user        = (SELECT id FROM sys_menu WHERE menu_path = '/system/user'          LIMIT 1);
SET @menu_role        = (SELECT id FROM sys_menu WHERE menu_path = '/system/role'          LIMIT 1);
SET @menu_permission  = (SELECT id FROM sys_menu WHERE menu_path = '/system/permission'    LIMIT 1);
SET @menu_org         = (SELECT id FROM sys_menu WHERE menu_path = '/system/organization'  LIMIT 1);
SET @menu_rank        = (SELECT id FROM sys_menu WHERE menu_path = '/rank'                 LIMIT 1);
SET @menu_cards       = (SELECT id FROM sys_menu WHERE menu_path = '/cards'                LIMIT 1);
SET @menu_terminal    = (SELECT id FROM sys_menu WHERE menu_path = '/terminal-manage'      LIMIT 1);
SET @menu_oplog       = (SELECT id FROM sys_menu WHERE menu_path = '/system/operation-log' LIMIT 1);
SET @menu_aiconfig    = (SELECT id FROM sys_menu WHERE menu_path = '/system/ai-config'     LIMIT 1);

-- 3.3.1 V3 基础按钮权限码（主机管理，id 1~4）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (1,  'host:list',          'host:list',          'BUTTON', @menu_host, NULL, 1, @seed_time, @seed_time),
  (2,  'host:add',           'host:add',           'BUTTON', @menu_host, NULL, 1, @seed_time, @seed_time),
  (3,  'host:update',        'host:update',        'BUTTON', @menu_host, NULL, 1, @seed_time, @seed_time),
  (4,  'host:delete',        'host:delete',        'BUTTON', @menu_host, NULL, 1, @seed_time, @seed_time);

-- 3.3.2 用户管理（id 5~9）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (5,  'user:list',          'user:list',          'BUTTON', @menu_user, NULL, 1, @seed_time, @seed_time),
  (6,  'user:add',           'user:add',           'BUTTON', @menu_user, NULL, 1, @seed_time, @seed_time),
  (7,  'user:update',        'user:update',        'BUTTON', @menu_user, NULL, 1, @seed_time, @seed_time),
  (8,  'user:delete',        'user:delete',        'BUTTON', @menu_user, NULL, 1, @seed_time, @seed_time),
  (9,  'user:assign',        'user:assign',        'BUTTON', @menu_user, NULL, 1, @seed_time, @seed_time);

-- 3.3.3 角色管理（id 10~14）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (10, 'role:list',          'role:list',          'BUTTON', @menu_role, NULL, 1, @seed_time, @seed_time),
  (11, 'role:add',           'role:add',           'BUTTON', @menu_role, NULL, 1, @seed_time, @seed_time),
  (12, 'role:update',        'role:update',        'BUTTON', @menu_role, NULL, 1, @seed_time, @seed_time),
  (13, 'role:delete',        'role:delete',        'BUTTON', @menu_role, NULL, 1, @seed_time, @seed_time),
  (14, 'role:assign',        'role:assign',        'BUTTON', @menu_role, NULL, 1, @seed_time, @seed_time);

-- 3.3.4 权限管理（id 15~18）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (15, 'permission:list',    'permission:list',    'BUTTON', @menu_permission, NULL, 1, @seed_time, @seed_time),
  (16, 'permission:add',     'permission:add',     'BUTTON', @menu_permission, NULL, 1, @seed_time, @seed_time),
  (17, 'permission:update',  'permission:update',  'BUTTON', @menu_permission, NULL, 1, @seed_time, @seed_time),
  (18, 'permission:delete',  'permission:delete',  'BUTTON', @menu_permission, NULL, 1, @seed_time, @seed_time);

-- 3.3.5 排名（id 19）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (19, 'rank:list',          'rank:list',          'BUTTON', @menu_rank, NULL, 1, @seed_time, @seed_time);

-- 3.3.6 学习卡片（id 20~23）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (20, 'card:list',          'card:list',          'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (21, 'card:add',           'card:add',           'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (22, 'card:update',        'card:update',        'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (23, 'card:delete',        'card:delete',        'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time);

-- 3.3.7 知识点（id 24~27）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (24, 'knowledge:list',     'knowledge:list',     'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (25, 'knowledge:add',      'knowledge:add',      'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (26, 'knowledge:update',   'knowledge:update',   'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time),
  (27, 'knowledge:delete',   'knowledge:delete',   'BUTTON', @menu_cards, NULL, 1, @seed_time, @seed_time);

-- 3.3.8 SSH连接 + 组织管理（id 28~32）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (28, 'ssh:connect',        'ssh:connect',        'BUTTON', @menu_host, NULL, 1, @seed_time, @seed_time),
  (29, 'organization:list',   'organization:list',   'BUTTON', @menu_org, NULL, 1, @seed_time, @seed_time),
  (30, 'organization:add',    'organization:add',    'BUTTON', @menu_org, NULL, 1, @seed_time, @seed_time),
  (31, 'organization:update', 'organization:update', 'BUTTON', @menu_org, NULL, 1, @seed_time, @seed_time),
  (32, 'organization:delete', 'organization:delete', 'BUTTON', @menu_org, NULL, 1, @seed_time, @seed_time);

-- 3.3.9 V3 前端专用按钮码（导出/启用禁用/刷新，id 41~51）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (41, 'host:export',         '主机导出',     'BUTTON', @menu_host,       NULL, 1, @seed_time, @seed_time),
  (42, 'user:export',         '用户导出',     'BUTTON', @menu_user,       NULL, 1, @seed_time, @seed_time),
  (43, 'role:export',         '角色导出',     'BUTTON', @menu_role,       NULL, 1, @seed_time, @seed_time),
  (44, 'permission:export',   '权限导出',     'BUTTON', @menu_permission, NULL, 1, @seed_time, @seed_time),
  (45, 'organization:export', '组织导出',     'BUTTON', @menu_org,        NULL, 1, @seed_time, @seed_time),
  (46, 'card:export',         '学习卡片导出', 'BUTTON', @menu_cards,      NULL, 1, @seed_time, @seed_time),
  (47, 'knowledge:export',    '知识点导出',   'BUTTON', @menu_cards,      NULL, 1, @seed_time, @seed_time),
  (48, 'rank:export',         '排名导出',     'BUTTON', @menu_rank,       NULL, 1, @seed_time, @seed_time),
  (49, 'user:enable',         '启用用户',     'BUTTON', @menu_user,       NULL, 1, @seed_time, @seed_time),
  (50, 'user:disable',        '禁用用户',     'BUTTON', @menu_user,       NULL, 1, @seed_time, @seed_time),
  (51, 'rank:refresh',        '刷新排名',     'BUTTON', @menu_rank,       NULL, 1, @seed_time, @seed_time);

-- 3.3.10 V4 按钮码（快速命令/终端/主机分组，id 57~75）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (57, 'command:list',         'command:list',         'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (58, 'command:add',          'command:add',          'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (59, 'command:update',       'command:update',       'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (60, 'command:delete',       'command:delete',       'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (61, 'command:export',       'command:export',       'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (62, 'command:group:list',   'command:group:list',   'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (63, 'command:group:add',    'command:group:add',    'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (64, 'command:group:update', 'command:group:update', 'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (65, 'command:group:delete', 'command:group:delete', 'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (66, 'host-group:list',      'host-group:list',      'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (67, 'host-group:add',       'host-group:add',       'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (68, 'host-group:update',    'host-group:update',    'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (69, 'host-group:delete',    'host-group:delete',    'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (70, 'terminal:list',        'terminal:list',        'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (71, 'terminal:create',      'terminal:create',      'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (72, 'command:*',            'command:*',            'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (73, 'command:group:*',      'command:group:*',      'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (74, 'host-group:*',         'host-group:*',         'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (75, 'terminal:*',           'terminal:*',           'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time);

-- 3.3.11 V5 按钮码（上机考试，id 76~86）
--       注：上机考试暂无独立菜单，挂到终端管理菜单下（后续可新增考试菜单）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (76, 'exam:question:list',    'exam:question:list',    'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (77, 'exam:question:add',     'exam:question:add',     'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (78, 'exam:question:update',  'exam:question:update',  'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (79, 'exam:question:delete',  'exam:question:delete',  'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (80, 'exam:question:online',  'exam:question:online',  'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (81, 'exam:question:offline', 'exam:question:offline', 'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (82, 'exam:list',             'exam:list',             'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (83, 'exam:practice',         'exam:practice',         'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (84, 'exam:grade',            'exam:grade',            'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (85, 'exam:record:list',      'exam:record:list',      'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time),
  (86, 'exam:record:listAll',   'exam:record:listAll',   'BUTTON', @menu_terminal, NULL, 1, @seed_time, @seed_time);

-- 3.3.12 V6 按钮码（操作日志，id 87~89）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (87, 'log:list',   'log:list',   'BUTTON', @menu_oplog, NULL, 1, @seed_time, @seed_time),
  (88, 'log:delete', 'log:delete', 'BUTTON', @menu_oplog, NULL, 1, @seed_time, @seed_time),
  (89, 'log:export', 'log:export', 'BUTTON', @menu_oplog, NULL, 1, @seed_time, @seed_time);

-- 3.3.13 V7 新增权限码（AI配置/评分，id 90~92）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (90, 'ai:config',             'AI配置查看',         'BUTTON', @menu_aiconfig, NULL, 1, @seed_time, @seed_time),
  (91, 'ai:config:save',        'AI配置保存',         'BUTTON', @menu_aiconfig, NULL, 1, @seed_time, @seed_time),
  (92, 'ai:grade',              'AI评分',             'BUTTON', @menu_aiconfig, NULL, 1, @seed_time, @seed_time);

-- 3.3.14 V8 新增权限码（菜单管理 menu:*，id 93~96）
INSERT IGNORE INTO permission (id, code, name, type, menu_id, sort, status, created_at, updated_at) VALUES
  (93, 'menu:list',   '菜单列表', 'BUTTON', @menu_permission, 10, 1, @seed_time, @seed_time),
  (94, 'menu:add',    '菜单新增', 'BUTTON', @menu_permission, 11, 1, @seed_time, @seed_time),
  (95, 'menu:update', '菜单编辑', 'BUTTON', @menu_permission, 12, 1, @seed_time, @seed_time),
  (96, 'menu:delete', '菜单删除', 'BUTTON', @menu_permission, 13, 1, @seed_time, @seed_time);

-- ============================================================
-- Part 4: admin 角色全授权（INSERT IGNORE 幂等）
-- ============================================================

-- 4.1 super-admin 拥有全部权限码（按 code 反查，INSERT IGNORE 保证幂等）
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin';


