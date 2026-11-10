-- ShellForge V5 增量迁移脚本（已存在库使用，新库请直接用 1create_table.sql）
-- 说明：
--   1) 本脚本对"已存在 V3/V4 数据的库"幂等执行：新表 IF NOT EXISTS；
--      V5 权限码以 code 唯一键 / INSERT IGNORE 保证可重复执行。
--   2) 运行前建议备份数据库；建议在应用启动（DataInitializer 仅对空库生效）之外单独执行本脚本完成旧库升级。
--   3) 时间基线固定，保证种子可重复。
--   4) 角色-权限授予使用子查询关联 super-admin，INSERT IGNORE 保证幂等。

SET @seed_time = '2025-01-01 00:00:00';
SET @db = DATABASE();

-- ---------------- 1. V5 新表（幂等） ----------------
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
  status              VARCHAR(16)  NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态：IN_PROGRESS/SUBMITTED/GRADED/ABANDONED',
  created_at          DATETIME     NOT NULL COMMENT '创建时间',
  updated_at          DATETIME     NOT NULL COMMENT '更新时间',
  INDEX idx_er_user (user_id),
  INDEX idx_er_question (question_id),
  INDEX idx_er_status (status),
  INDEX idx_er_start_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机练习记录';

-- ---------------- 2. 注入 V5 按钮码（幂等，依赖 code 唯一） ----------------
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  ('exam:question:list',    'exam:question:list',    'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:question:add',     'exam:question:add',     'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:question:update',  'exam:question:update',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:question:delete',  'exam:question:delete',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:question:online',  'exam:question:online',  'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:question:offline', 'exam:question:offline', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:list',             'exam:list',             'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:practice',         'exam:practice',         'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:grade',            'exam:grade',            'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:record:list',      'exam:record:list',      'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('exam:record:listAll',   'exam:record:listAll',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- ---------------- 3. 授予 super-admin 全部 V5 新码（幂等） ----------------
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN (
    'exam:question:list','exam:question:add','exam:question:update','exam:question:delete',
    'exam:question:online','exam:question:offline',
    'exam:list','exam:practice','exam:grade',
    'exam:record:list','exam:record:listAll'
  );
