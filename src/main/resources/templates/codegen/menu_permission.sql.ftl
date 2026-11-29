-- 评审草案，不会由 Flyway 自动执行：${esc.lineComment(names.moduleName)} / ${esc.lineComment(names.menuName)}
-- 由 Codify 代码生成器生成（表 ${esc.lineComment(meta.tableName)}）
-- 人工复核菜单归属、MENU 权限与角色授权后，复制到下一版本 V*__*.sql 迁移文件。

START TRANSACTION;

INSERT INTO sys_menu (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT ${esc.sqlString(names.moduleName)}, ${esc.sqlString(opts.moduleIcon)}, NULL, NULL, 'BasicLayout', 0, ${opts.moduleSort}, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = 0 AND module_name = ${esc.sqlString(names.moduleName)}
);
SET @module_id = (
    SELECT id FROM sys_menu WHERE parent_id = 0 AND module_name = ${esc.sqlString(names.moduleName)} ORDER BY id LIMIT 1
);

INSERT INTO sys_menu (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, ${esc.sqlString(names.menuName)}, ${esc.sqlString(names.menuPath)}, ${esc.sqlString(names.component)}, @module_id, ${opts.menuSort}, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE parent_id = @module_id AND menu_path = ${esc.sqlString(names.menuPath)}
);
SET @menu_id = (
    SELECT id FROM sys_menu WHERE parent_id = @module_id AND menu_path = ${esc.sqlString(names.menuPath)} ORDER BY id LIMIT 1
);

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT ${esc.sqlString(names.permissionPrefix + ':list')}, ${esc.sqlString(names.menuName + '-查询')}, 'BUTTON', @menu_id, 0, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM permission WHERE code = ${esc.sqlString(names.permissionPrefix + ':list')});
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT ${esc.sqlString(names.permissionPrefix + ':add')}, ${esc.sqlString(names.menuName + '-新增')}, 'BUTTON', @menu_id, 0, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM permission WHERE code = ${esc.sqlString(names.permissionPrefix + ':add')});
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT ${esc.sqlString(names.permissionPrefix + ':update')}, ${esc.sqlString(names.menuName + '-修改')}, 'BUTTON', @menu_id, 0, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM permission WHERE code = ${esc.sqlString(names.permissionPrefix + ':update')});
INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT ${esc.sqlString(names.permissionPrefix + ':delete')}, ${esc.sqlString(names.menuName + '-删除')}, 'BUTTON', @menu_id, 0, 1, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM permission WHERE code = ${esc.sqlString(names.permissionPrefix + ':delete')});

UPDATE permission SET menu_id = @menu_id, updated_at = NOW()
WHERE code IN (${esc.sqlString(names.permissionPrefix + ':list')}, ${esc.sqlString(names.permissionPrefix + ':add')}, ${esc.sqlString(names.permissionPrefix + ':update')}, ${esc.sqlString(names.permissionPrefix + ':delete')})
  AND menu_id IS NULL;

COMMIT;
