-- ============================================================
-- ShellForge V11 上机考试模块 + 练习记录查询增强 迁移（幂等，可重复执行）
-- 对应架构文档：docs/ARCH-上机考试与练习记录-2026-09-16.md §2.2
-- 执行方式：mysql -u root -p shellforge < SQL/11_exam_module_migration.sql
-- 前置条件：V10 结构已存在（exam_question / exam_record / organization / host 等）
-- 幂等保证：列存在性检测 + 索引存在性检测 + CREATE TABLE IF NOT EXISTS
-- ============================================================

-- ============================================================
-- Step 1: exam_question 增量字段（题库增强 QBK-02/03）
-- ============================================================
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

-- ============================================================
-- Step 2: exam_record 增量字段（改分留痕锚点 EXR-04/05 + 考试作答关联）
-- ============================================================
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

-- ============================================================
-- Step 3: 考试主表（试卷 + 时间窗口 + 发布，一表两用，草稿即未发布试卷）
-- ============================================================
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

-- ============================================================
-- Step 4: 考试-题目关联（分值 + 快照，回扣 QBK-06/#7）
-- ============================================================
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

-- ============================================================
-- Step 5: 考试发布范围（扁平组织多选）
-- ============================================================
CREATE TABLE IF NOT EXISTS exam_org (
  id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id BIGINT NOT NULL,
  org_id  BIGINT NOT NULL COMMENT 'FK→organization',
  UNIQUE KEY uk_exam_org (exam_id, org_id),
  KEY idx_eo_org (org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试发布组织范围';

-- ============================================================
-- Step 6: 考试主机范围（EXA-04；为空 = 沿用自选主机并留痕）
-- ============================================================
CREATE TABLE IF NOT EXISTS exam_host (
  id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id BIGINT NOT NULL,
  host_id BIGINT NOT NULL COMMENT 'FK→host',
  UNIQUE KEY uk_exam_host (exam_id, host_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试可用主机范围';

-- ============================================================
-- Step 7: 学生作答主记录（学生 × 考试）
-- ============================================================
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

-- ============================================================
-- Step 8: 逐题作答（学生 × 考试 × 题目）
-- ============================================================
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

-- ============================================================
-- Step 9: 改分留痕（EXR-05，练习与考试批阅共用）
-- ============================================================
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

-- ============================================================
-- 完成
-- ============================================================
SELECT 'V11 exam module migration completed successfully' AS result;
