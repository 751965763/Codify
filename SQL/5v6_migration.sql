-- ShellForge V6 增量迁移脚本（已存在库使用，新库请直接用 1create_table.sql）
-- 说明：
--   1) 本脚本对"已存在 V3/V4/V5 数据的库"幂等执行：新表 CREATE TABLE IF NOT EXISTS；
--      V6 权限码以 code 唯一键 / INSERT IGNORE 保证可重复执行。
--   2) 运行前建议备份数据库；建议在应用启动（DataInitializer 仅对新库生效）之外单独执行本脚本完成旧库升级。
--   3) 时间基线固定，保证种子可重复。
--   4) 角色-权限授予使用子查询关联 super-admin，INSERT IGNORE 保证幂等。

SET @seed_time = '2025-01-01 00:00:00';
SET @db = DATABASE();

-- ---------------- 1. V6 新表（幂等） ----------------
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

-- ---------------- 2. 注入 V6 按钮码（幂等，依赖 code 唯一） ----------------
INSERT IGNORE INTO permission (code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at) VALUES
  ('log:list',   'log:list',   'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('log:delete', 'log:delete', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time),
  ('log:export', 'log:export', 'BUTTON', NULL, NULL, NULL, NULL, 1, @seed_time, @seed_time);

-- ---------------- 3. 授予 super-admin 全部 V6 新码（幂等） ----------------
INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN ('log:list', 'log:delete', 'log:export');
