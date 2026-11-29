-- =============================================================================
-- V9：操作日志增加业务执行前后状态快照
-- 两列均允许为空，历史日志和未配置状态表达式的操作无需回填。
-- =============================================================================

ALTER TABLE `sys_operation_log`
  ADD COLUMN `before_state` text NULL COMMENT '业务执行前状态快照（脱敏短JSON）' AFTER `oper_param`,
  ADD COLUMN `after_state` text NULL COMMENT '业务执行后状态快照（脱敏短JSON）' AFTER `before_state`;
