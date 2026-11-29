-- V12：补齐上机题目名称列，修复实体 INSERT 与题目投影引用不存在字段的问题。
-- 历史数据允许为空，新题目名称由创建请求校验；前端输入上限为 256 字符。
ALTER TABLE `exam_question`
  ADD COLUMN `name` VARCHAR(256) NULL COMMENT '题目名称' AFTER `title`;
