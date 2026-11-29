-- =============================================================================
-- V6：操作日志补充 username 冗余列
-- 背景：SysOperationLog 实体（V9）新增 username 字段，但 V1 基线表结构中没有该列，
--       MyBatis-Plus 查询会抛 Unknown column 'username'，导致操作日志列表接口 500、
--       前端显示「暂无内容」；同时异步写入也因缺列持续失败。
-- =============================================================================

ALTER TABLE `sys_operation_log`
  ADD COLUMN `username` varchar(128) DEFAULT NULL COMMENT '操作用户名（冗余，V9 新增）' AFTER `oper_user`;

CREATE INDEX `idx_ol_username` ON `sys_operation_log` (`username`);
