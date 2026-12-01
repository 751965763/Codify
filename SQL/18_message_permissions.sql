-- V18：为消息中心补齐自助权限，并授予教学角色。
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT seed.code, seed.code, 'BUTTON', NULL, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (
    SELECT 'self:message:view' AS code
    UNION ALL SELECT 'self:message:update'
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM permission existing WHERE existing.code = seed.code
);

INSERT INTO role_permission (role_id, permission_id)
SELECT teaching_role.id, message_permission.id
FROM `role` teaching_role
JOIN permission message_permission ON message_permission.code IN (
    'self:message:view', 'self:message:update'
)
WHERE teaching_role.code IN ('super-admin', 'teacher', 'student')
  AND NOT EXISTS (
      SELECT 1 FROM role_permission existing
      WHERE existing.role_id = teaching_role.id
        AND existing.permission_id = message_permission.id
  );
