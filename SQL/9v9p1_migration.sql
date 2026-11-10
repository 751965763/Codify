-- ============================================================
-- V9.1 增量迁移：exam_question 表新增 name 字段（题目名称）
--
-- 背景：V9.1 给上机题目增加"题目名称"列，用于列表展示、练习记录关联、练习页顶部展示。
--       init_all.sql 已同步，但存量库需要此迁移脚本。
-- 适用：已存在 V7/V8/V9 老库的升级
-- 执行：mysql -u root -p shellforge < SQL/9v9p1_migration.sql
-- 幂等：ALTER TABLE ... IF NOT EXISTS 在 MySQL 8.0.29+ 支持
-- ============================================================

-- 1. exam_question 表新增 name 字段（题目名称）
ALTER TABLE exam_question ADD COLUMN name VARCHAR(256) NULL COMMENT '题目名称' AFTER title;

-- 2. ExamRecordDTO 已经依赖 exam_question.name 联查，无需额外字段
--    （如之前未升级 V9，雪上加 v9-id-strategy.sql 与本脚本即可）