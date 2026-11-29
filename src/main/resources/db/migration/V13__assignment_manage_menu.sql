-- V13：将作业管理从课程详情拆分为独立菜单，并为存量库补齐菜单权限和角色授权。
-- 单子菜单模块会被前端合并为独立路由，路径为 /assignments/manage。
INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT '作业管理', 'lucide:clipboard-list', NULL, NULL, 'BasicLayout', 0, 4, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu
    WHERE module_name = '作业管理' AND parent_id = 0 AND menu_path IS NULL
);

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, '作业管理', '/assignments/manage', 'codify/assignment/manage/index',
       assignment_module.id, 10, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM sys_menu assignment_module
WHERE assignment_module.module_name = '作业管理'
  AND assignment_module.parent_id = 0
  AND assignment_module.menu_path IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM sys_menu existing WHERE existing.menu_path = '/assignments/manage'
  );

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT CONCAT('menu:', menu.id), '菜单:作业管理', 'MENU', menu.id, 0, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM sys_menu menu
WHERE menu.menu_path = '/assignments/manage'
  AND NOT EXISTS (
      SELECT 1 FROM permission existing
      WHERE existing.code = CONCAT('menu:', menu.id)
  );

INSERT INTO role_permission (role_id, permission_id)
SELECT super_admin_role.id, menu_permission.id
FROM `role` super_admin_role
JOIN permission menu_permission
  ON menu_permission.code = CONCAT('menu:', (
      SELECT id FROM sys_menu WHERE menu_path = '/assignments/manage' LIMIT 1
  ))
WHERE super_admin_role.code = 'super-admin'
  AND NOT EXISTS (
      SELECT 1 FROM role_permission existing
      WHERE existing.role_id = super_admin_role.id
        AND existing.permission_id = menu_permission.id
  );

INSERT INTO role_permission (role_id, permission_id)
SELECT DISTINCT business_grant.role_id, menu_permission.id
FROM role_permission business_grant
JOIN permission business_permission
  ON business_permission.id = business_grant.permission_id
 AND business_permission.code = 'edu:assignment:list'
JOIN permission menu_permission
  ON menu_permission.code = CONCAT('menu:', (
      SELECT id FROM sys_menu WHERE menu_path = '/assignments/manage' LIMIT 1
  ))
WHERE NOT EXISTS (
    SELECT 1 FROM role_permission existing
    WHERE existing.role_id = business_grant.role_id
      AND existing.permission_id = menu_permission.id
);
