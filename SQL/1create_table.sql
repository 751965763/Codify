-- ShellForge 数据库表结构（单一可信来源）
-- 说明：
--   1) 本文件由旧 schema.sql 迁移而来，已为每张表、每个字段补充 MySQL COMMENT。
--   2) 新增 organization 表；user 表新增 org_id（软关联 organization.id，允许为空，不加外键）。
--   3) Docker 启动时由 MySQL 容器挂载到 /docker-entrypoint-initdb.d 自动执行建库与建表。
--      本地开发可手动导入：mysql shellforge < SQL/1create_table.sql
--   字符集统一 utf8mb4，库名 shellforge。

CREATE TABLE IF NOT EXISTS host (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主机ID',
  name          VARCHAR(128)  DEFAULT NULL COMMENT '主机名称',
  ip            VARCHAR(64)   NOT NULL COMMENT '主机IP',
  port          INT           NOT NULL DEFAULT 22 COMMENT 'SSH端口',
  username      VARCHAR(128)  NOT NULL COMMENT '登录用户名',
  auth_type     VARCHAR(16)   NOT NULL COMMENT '认证方式：PASSWORD/KEY',
  password_enc  VARCHAR(512)  DEFAULT NULL COMMENT '加密后的登录密码',
  private_key_enc TEXT        DEFAULT NULL COMMENT '加密后的私钥',
  passphrase_enc VARCHAR(512) DEFAULT NULL COMMENT '加密后的私钥口令',
  enabled       TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否启用：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_host_ip_port_user (ip, port, username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SSH主机';

-- 注意：user 为 MySQL 保留字，建表名使用反引号转义，实体侧以 @TableName("`user`") 对应。
CREATE TABLE IF NOT EXISTS `user` (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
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

CREATE TABLE IF NOT EXISTS role (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '角色ID',
  name          VARCHAR(64)   NOT NULL COMMENT '角色名称',
  code          VARCHAR(64)   NOT NULL COMMENT '角色编码（唯一）',
  description   VARCHAR(255)  DEFAULT NULL COMMENT '角色描述',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

CREATE TABLE IF NOT EXISTS permission (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '权限ID',
  code          VARCHAR(128)  NOT NULL COMMENT '权限码（唯一，如 user:list / menu:system:user）',
  name          VARCHAR(64)   NOT NULL COMMENT '权限名称',
  type          VARCHAR(16)   NOT NULL COMMENT '类型：MENU/BUTTON/API',
  resource      VARCHAR(255)  DEFAULT NULL COMMENT '资源（前端路由或接口路径）',
  parent_id     BIGINT        DEFAULT NULL COMMENT '父级权限ID（菜单树用）',
  sort          INT           DEFAULT NULL COMMENT '排序',
  icon          VARCHAR(64)   DEFAULT NULL COMMENT '菜单图标',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_permission_code (code),
  KEY idx_permission_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限（菜单/按钮）';

CREATE TABLE IF NOT EXISTS user_role (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户-角色关联ID',
  user_id       BIGINT        NOT NULL COMMENT '用户ID',
  role_id       BIGINT        NOT NULL COMMENT '角色ID',
  UNIQUE KEY uk_user_role (user_id, role_id),
  KEY idx_user_role_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联';

CREATE TABLE IF NOT EXISTS role_permission (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '角色-权限关联ID',
  role_id       BIGINT        NOT NULL COMMENT '角色ID',
  permission_id BIGINT        NOT NULL COMMENT '权限ID',
  UNIQUE KEY uk_role_perm (role_id, permission_id),
  KEY idx_rp_perm (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限关联';

CREATE TABLE IF NOT EXISTS practice_session (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '练习会话ID',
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

CREATE TABLE IF NOT EXISTS practice_command (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '练习命令ID',
  session_id    BIGINT        NOT NULL COMMENT '会话ID',
  seq           INT           NOT NULL COMMENT '命令序号',
  content       TEXT          DEFAULT NULL COMMENT '命令内容',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  KEY idx_pc_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习命令';

CREATE TABLE IF NOT EXISTS learning_card (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '学习卡片ID',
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

CREATE TABLE IF NOT EXISTS knowledge_point (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '知识点ID',
  name          VARCHAR(128)  NOT NULL COMMENT '知识点名称',
  description   VARCHAR(512)  DEFAULT NULL COMMENT '描述',
  category      VARCHAR(64)   DEFAULT NULL COMMENT '分类',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点';

CREATE TABLE IF NOT EXISTS card_knowledge_point (
  id                    BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '卡片-知识点关联ID',
  card_id               BIGINT NOT NULL COMMENT '卡片ID',
  knowledge_point_id    BIGINT NOT NULL COMMENT '知识点ID',
  UNIQUE KEY uk_card_kp (card_id, knowledge_point_id),
  KEY idx_ckp_kp (knowledge_point_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='卡片-知识点关联';

-- 组织：单级扁平结构，不做父子树；与 user 通过 org_id 软关联（不强外键）。
CREATE TABLE IF NOT EXISTS organization (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '组织ID',
  name          VARCHAR(128)  NOT NULL COMMENT '组织名称',
  code          VARCHAR(64)   NOT NULL COMMENT '组织编码（唯一）',
  description   VARCHAR(255)  DEFAULT NULL COMMENT '组织描述',
  status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at    DATETIME      NOT NULL COMMENT '创建时间',
  updated_at    DATETIME      NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_org_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组织';

-- =========================================================
-- V4 增量表结构（快速命令分组 / 快速命令 / 主机分组 + host.group_id）
-- 新库直接执行本文件；已存在库请用 SQL/3v4_migration.sql。
-- =========================================================

-- 6.13 快速命令分组（扁平，无 parent_id；与主机分组独立）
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

-- 6.14 快速命令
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

-- 6.15 主机分组（树形自关联）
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

-- 6.1 Host 增加 group_id（兼容旧数据，可空）
ALTER TABLE host ADD COLUMN group_id BIGINT DEFAULT NULL COMMENT '所属主机分组ID（可空=未分组）' AFTER enabled;
ALTER TABLE host ADD KEY idx_host_group (group_id);

-- =========================================================
-- V5 增量表结构（追加到本文件；已存在库请用 SQL/4v5_migration.sql）
-- =========================================================

-- 6.16 上机题目
CREATE TABLE IF NOT EXISTS exam_question (
  id                  BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '题目ID',
  title               TEXT         NOT NULL COMMENT '题目要求（支持Markdown，含<!--page-->分页标记）',
  reference_answer    TEXT         NOT NULL COMMENT '参考答案（JSON格式，含type/version/commands/options）',
  difficulty          VARCHAR(16)  NOT NULL COMMENT '难易程度：EASY/MEDIUM/HARD',
  score               INT          NOT NULL COMMENT '分值（满分，正整数）',
  suggested_duration  INT          NULL     COMMENT '建议练习时长（分钟，非必填）',
  is_online           TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否上线：0=下线 1=上线',
  recommended_group_id BIGINT      NULL     COMMENT '推荐快速命令分组ID（FK→quick_command_group，非必填）',
  created_by          BIGINT       NULL     COMMENT '创建人用户ID',
  created_at          DATETIME     NOT NULL COMMENT '创建时间',
  updated_at          DATETIME     NOT NULL COMMENT '更新时间',
  INDEX idx_eq_online (is_online),
  INDEX idx_eq_difficulty (difficulty)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机题目';

-- 6.17 上机练习记录
CREATE TABLE IF NOT EXISTS exam_record (
  id                  BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  question_id         BIGINT       NOT NULL COMMENT '练习题目ID（FK→exam_question）',
  user_id             BIGINT       NOT NULL COMMENT '练习用户ID（FK→user）',
  host_id             BIGINT       NOT NULL COMMENT '练习所用主机ID（FK→host）',
  practice_session_id BIGINT       NULL     COMMENT '关联的练习会话ID（FK→practice_session，用于命令采集）',
  start_time          DATETIME     NOT NULL COMMENT '开始时间（进入练习页面时创建）',
  end_time            DATETIME     NULL     COMMENT '结束时间（提交评分时填入）',
  duration_sec        INT          NULL     COMMENT '实际练习时长（秒）',
  score               INT          NULL     COMMENT '得分（提交评分后填入，NULL=未评分）',
  score_detail        TEXT         NULL     COMMENT '评分明细（JSON：{matched,total,rate,details:[{expected,actual,match}]}）',
  transcript          MEDIUMTEXT   NULL     COMMENT '终端会话记录（命令+输出快照，交卷时上报，V12）',
  submit_screenshot   VARCHAR(1024) NULL    COMMENT '完成练习提交的截图URL(多个逗号分隔,V14)',
  submit_output       MEDIUMTEXT   NULL     COMMENT '完成练习提交的命令行结果(V14)',
  finish_time         DATETIME     NULL     COMMENT '完成练习时间(V14)',
  status              VARCHAR(16)  NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态：IN_PROGRESS/SUBMITTED/GRADED/ABANDONED',
  created_at          DATETIME     NOT NULL COMMENT '创建时间',
  updated_at          DATETIME     NOT NULL COMMENT '更新时间',
  INDEX idx_er_user (user_id),
  INDEX idx_er_question (question_id),
  INDEX idx_er_status (status),
  INDEX idx_er_start_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机练习记录';

-- =========================================================
-- V6 增量表结构（追加到本文件；已存在库请用 SQL/5v6_migration.sql）
-- =========================================================

-- 6.18 操作日志
CREATE TABLE IF NOT EXISTS sys_operation_log (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '日志ID',
  oper_user         VARCHAR(128)    NOT NULL COMMENT '操作人用户名（与 user.username 软关联，非FK）',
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
  INDEX idx_ol_oper_type (oper_type),
  INDEX idx_ol_oper_path (oper_path)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统操作日志（V6新增，append-only，无updated_at）';

-- =========================================================
-- V11 增量表结构（上机考试模块 + 练习记录查询增强）
-- 追加到本文件保证新环境一键建表；已存在库请用 SQL/11_exam_module_migration.sql
-- =========================================================

-- V11.1 exam_question 增量列（题目类型 + 客观题内容）
SET @c1 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_question' AND COLUMN_NAME = 'question_type');
SET @s1 = IF(@c1 = 0,
  'ALTER TABLE exam_question ADD COLUMN question_type VARCHAR(16) NOT NULL DEFAULT ''HANDS_ON'' COMMENT ''题目类型：HANDS_ON=上机操作题 OBJECTIVE=客观题'' AFTER reference_answer',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s1; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c2 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_question' AND COLUMN_NAME = 'objective_content');
SET @s2 = IF(@c2 = 0,
  'ALTER TABLE exam_question ADD COLUMN objective_content TEXT NULL COMMENT ''客观题内容 JSON：{stem,options:[{key:"A",text:"..."}...],correctKeys:["A"],objectiveType:"SINGLE|MULTI|JUDGE"}'' AFTER question_type',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s2; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- V11.2 exam_record 增量列（改分留痕 + 考试作答关联）
SET @c3 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'manual_score');
SET @s3 = IF(@c3 = 0,
  'ALTER TABLE exam_record ADD COLUMN manual_score INT NULL COMMENT ''教师改分后的最终得分（NULL=未人工干预，展示用 COALESCE(manual_score, score)）'' AFTER score',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s3; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c4 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'adjust_comment');
SET @s4 = IF(@c4 = 0,
  'ALTER TABLE exam_record ADD COLUMN adjust_comment VARCHAR(512) NULL COMMENT ''最近一次改分批注'' AFTER manual_score',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s4; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c5 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'exam_answer_id');
SET @s5 = IF(@c5 = 0,
  'ALTER TABLE exam_record ADD COLUMN exam_answer_id BIGINT NULL COMMENT ''考试作答行ID（非考试练习为 NULL）''',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s5; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @i1 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND INDEX_NAME = 'idx_er_exam_answer');
SET @s6 = IF(@i1 = 0,
  'ALTER TABLE exam_record ADD KEY idx_er_exam_answer (exam_answer_id)',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s6; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- V12 exam_record 终端会话记录（存量库升级补列；新建表已在 CREATE TABLE 中声明）
SET @c6 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'transcript');
SET @s7 = IF(@c6 = 0,
  'ALTER TABLE exam_record ADD COLUMN transcript MEDIUMTEXT NULL COMMENT ''终端会话记录（命令+输出快照，交卷时上报，V12）''',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s7; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- V14 exam_record 完成练习凭证列（存量库升级补列；新建表已在 CREATE TABLE 中声明）
-- 铁律：不带 AFTER 某列。简化版存量库列序不固定，依赖不存在的列会导致补列失败且无日志。
SET @c7 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'submit_screenshot');
SET @s8 = IF(@c7 = 0,
  'ALTER TABLE exam_record ADD COLUMN submit_screenshot VARCHAR(1024) NULL COMMENT ''完成练习提交的截图URL(多个逗号分隔,V14)''',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s8; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c8 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'submit_output');
SET @s9 = IF(@c8 = 0,
  'ALTER TABLE exam_record ADD COLUMN submit_output MEDIUMTEXT NULL COMMENT ''完成练习提交的命令行结果(V14)''',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s9; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @c9 = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_record' AND COLUMN_NAME = 'finish_time');
SET @s10 = IF(@c9 = 0,
  'ALTER TABLE exam_record ADD COLUMN finish_time DATETIME NULL COMMENT ''完成练习时间(V14)''',
  'SELECT 1 AS skip');
PREPARE stmt FROM @s10; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- V11.3 考试主表（试卷 + 时间窗口 + 发布，一表两用，草稿即未发布试卷）
CREATE TABLE IF NOT EXISTS exam (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '考试ID',
  name          VARCHAR(128) NOT NULL COMMENT '考试（试卷）名称',
  description   TEXT         NULL COMMENT '考试说明',
  start_time    DATETIME     NOT NULL COMMENT '考试开始时间',
  end_time      DATETIME     NOT NULL COMMENT '考试结束时间',
  duration_min  INT          NOT NULL COMMENT '考试时长（分钟）',
  status        VARCHAR(16)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/WITHDRAWN',
  total_score   INT          NOT NULL DEFAULT 0 COMMENT '试卷总分（保存题目时重算）',
  allow_reconnect TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许考试中重复连接主机（EXM-11 预留）',
  created_by    BIGINT       NULL,
  created_at    DATETIME     NOT NULL,
  updated_at    DATETIME     NOT NULL,
  KEY idx_exam_status (status), KEY idx_exam_start (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机考试';

-- V11.4 考试-题目关联（分值 + 快照）
CREATE TABLE IF NOT EXISTS exam_question_ref (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id      BIGINT NOT NULL COMMENT 'FK→exam',
  question_id  BIGINT NOT NULL COMMENT 'FK→exam_question',
  sort_no      INT    NOT NULL DEFAULT 0 COMMENT '卷内题号顺序',
  score        INT    NOT NULL COMMENT '本题分值',
  snapshot     TEXT   NULL COMMENT '组卷时题目快照 JSON：{title,name,questionType,referenceAnswer?,objectiveContent?}',
  UNIQUE KEY uk_eqr (exam_id, question_id),
  KEY idx_eqr_exam (exam_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试-题目关联';

-- V11.5 考试发布范围（扁平组织多选）
CREATE TABLE IF NOT EXISTS exam_org (
  id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id BIGINT NOT NULL,
  org_id  BIGINT NOT NULL COMMENT 'FK→organization',
  UNIQUE KEY uk_exam_org (exam_id, org_id),
  KEY idx_eo_org (org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试发布组织范围';

-- V11.6 考试主机范围（为空 = 学生自选主机并留痕）
CREATE TABLE IF NOT EXISTS exam_host (
  id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id BIGINT NOT NULL,
  host_id BIGINT NOT NULL COMMENT 'FK→host',
  UNIQUE KEY uk_exam_host (exam_id, host_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试可用主机范围';

-- V11.7 学生作答主记录（学生 × 考试）
CREATE TABLE IF NOT EXISTS exam_session (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id        BIGINT NOT NULL COMMENT 'FK→exam',
  user_id        BIGINT NOT NULL COMMENT 'FK→user',
  enter_time     DATETIME NOT NULL COMMENT '首次进入时间（计时起点）',
  deadline       DATETIME NOT NULL COMMENT '作答截止 = min(exam.end_time, enter_time + duration_min)',
  submit_time    DATETIME NULL,
  duration_sec   INT NULL COMMENT '实际用时',
  status         VARCHAR(16) NOT NULL DEFAULT 'ENTERED' COMMENT 'ENTERED/SUBMITTED/AUTO_SUBMITTED',
  total_score    INT NULL COMMENT '总分 = 各 exam_answer.final_score 之和（交卷/批阅后重算）',
  review_status  VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待批阅/DONE已批阅',
  review_comment VARCHAR(512) NULL COMMENT '总评语',
  reviewed_by    BIGINT NULL,
  reviewed_at    DATETIME NULL,
  UNIQUE KEY uk_es (exam_id, user_id),
  KEY idx_es_user (user_id), KEY idx_es_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生考试作答记录';

-- V11.8 逐题作答（学生 × 考试 × 题目）
CREATE TABLE IF NOT EXISTS exam_answer (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id     BIGINT NOT NULL COMMENT 'FK→exam_session',
  question_ref_id BIGINT NOT NULL COMMENT 'FK→exam_question_ref',
  question_type  VARCHAR(16) NOT NULL COMMENT '冗余自快照：HANDS_ON/OBJECTIVE',
  answer_content TEXT NULL COMMENT '客观题作答 JSON：{selectedKeys:["A"]}；上机题为 NULL',
  auto_score     INT NULL COMMENT '自动分（客观题判分 / 上机题建议分）',
  auto_detail    TEXT NULL COMMENT '自动判分明细 JSON',
  manual_score   INT NULL COMMENT '教师批阅分',
  manual_comment VARCHAR(512) NULL COMMENT '教师评语',
  final_score    INT NULL COMMENT '最终分 = 教师覆盖优先，否则自动分',
  status         VARCHAR(16) NOT NULL DEFAULT 'UNANSWERED' COMMENT 'UNANSWERED/ANSWERED/GRADED',
  record_id      BIGINT NULL COMMENT '上机题关联的 exam_record.id（作答凭证）',
  answered_hosts TEXT NULL COMMENT '本题连接过的主机ID数组 JSON（EXA-04 留痕）',
  UNIQUE KEY uk_ea (session_id, question_ref_id),
  KEY idx_ea_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生逐题作答';

-- V11.9 改分留痕（练习与考试批阅共用）
CREATE TABLE IF NOT EXISTS score_adjust_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(16) NOT NULL COMMENT 'EXAM_RECORD / EXAM_ANSWER',
  target_id   BIGINT NOT NULL,
  old_score   INT NULL,
  new_score   INT NULL,
  comment     VARCHAR(512) NULL,
  operator_id BIGINT NOT NULL,
  created_at  DATETIME NOT NULL,
  KEY idx_sal_target (target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='改分留痕';
