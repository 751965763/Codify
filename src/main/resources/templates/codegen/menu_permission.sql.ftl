-- 菜单与权限初始化 SQL：${names.moduleName} / ${names.menuName}
-- 由 ShellForge 代码生成器生成（表 ${meta.tableName}）
-- 执行前请确认数据库可用；业务层已做幂等兜底

SET @module_id = NULL;
INSERT INTO sys_menu (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
VALUES ('${names.moduleName}', '${opts.moduleIcon}', NULL, NULL, 'BasicLayout', NULL, ${opts.moduleSort}, 1, NOW(), NOW());
SET @module_id = LAST_INSERT_ID();

INSERT INTO sys_menu (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
VALUES (NULL, NULL, '${names.menuName}', '${names.menuPath}', '${names.component}', @module_id, ${opts.menuSort}, 1, NOW(), NOW());
SET @menu_id = LAST_INSERT_ID();

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at) VALUES ('${names.permissionPrefix}:list', '${names.menuName}-查询', 'BUTTON', @menu_id, 0, 1, NOW(), NOW());
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at) VALUES ('${names.permissionPrefix}:add', '${names.menuName}-新增', 'BUTTON', @menu_id, 0, 1, NOW(), NOW());
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at) VALUES ('${names.permissionPrefix}:update', '${names.menuName}-修改', 'BUTTON', @menu_id, 0, 1, NOW(), NOW());
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at) VALUES ('${names.permissionPrefix}:delete', '${names.menuName}-删除', 'BUTTON', @menu_id, 0, 1, NOW(), NOW());
