-- V15：合并作业管理与上机练习为课程活动，并调整章节管理、上机考试归属。
INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT '课程活动', 'lucide:calendar-check', NULL, NULL, 'BasicLayout', 0, 4, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu
    WHERE module_name = '课程活动' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
);

SET @course_activity_module_id = (
    SELECT id FROM sys_menu
    WHERE module_name = '课程活动' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
    ORDER BY id LIMIT 1
);

UPDATE sys_menu
SET module_icon = 'lucide:calendar-check', sort = 4, status = 1, component = 'BasicLayout'
WHERE id = @course_activity_module_id;

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT '教学管理', 'lucide:graduation-cap', NULL, NULL, 'BasicLayout', 0, 3, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu
    WHERE module_name = '教学管理' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
);

SET @teaching_module_id = (
    SELECT id FROM sys_menu
    WHERE module_name = '教学管理' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
    ORDER BY id LIMIT 1
);

UPDATE sys_menu
SET module_icon = 'lucide:graduation-cap', sort = 3, status = 1, component = 'BasicLayout'
WHERE id = @teaching_module_id;

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, '章节管理', '/chapters', 'system/chapter/index',
       @teaching_module_id, 25, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_path = '/chapters');

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, menu_seed.menu_name, menu_seed.menu_path, menu_seed.component,
       @course_activity_module_id, menu_seed.sort, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (
    SELECT '作业管理' AS menu_name, '/assignments/manage' AS menu_path,
           'codify/assignment/manage/index' AS component, 10 AS sort
    UNION ALL SELECT '上机题目管理', '/exam/questions', 'codify/exam-question/index', 20
    UNION ALL SELECT '上机练习', '/exam/list', 'codify/exam-list/index', 30
    UNION ALL SELECT '上机考试', '/my-exam', 'codify/exam-take/index', 40
    UNION ALL SELECT '练习记录', '/exam/records', 'codify/exam-record/index', 50
    UNION ALL SELECT '上机任务统计', '/exam/statistics', 'codify/exam-statistics/index', 60
    UNION ALL SELECT '考试管理', '/exam/manage', 'codify/exam-manage/index', 70
    UNION ALL SELECT '文件管理', '/exam/files', 'codify/exam-files/index', 80
) menu_seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu existing WHERE existing.menu_path = menu_seed.menu_path
);

UPDATE sys_menu
SET parent_id = CASE WHEN menu_path = '/chapters' THEN @teaching_module_id ELSE @course_activity_module_id END,
    sort = CASE menu_path
        WHEN '/chapters' THEN 25
        WHEN '/assignments/manage' THEN 10
        WHEN '/exam/questions' THEN 20
        WHEN '/exam/list' THEN 30
        WHEN '/my-exam' THEN 40
        WHEN '/exam/records' THEN 50
        WHEN '/exam/statistics' THEN 60
        WHEN '/exam/manage' THEN 70
        WHEN '/exam/files' THEN 80
    END,
    status = 1
WHERE menu_path IN ('/chapters', '/assignments/manage', '/exam/questions', '/exam/list',
                    '/my-exam', '/exam/records', '/exam/statistics', '/exam/manage', '/exam/files');

DELETE legacy_module FROM sys_menu legacy_module
LEFT JOIN sys_menu child ON child.parent_id = legacy_module.id
WHERE (legacy_module.parent_id IS NULL OR legacy_module.parent_id = 0)
  AND legacy_module.module_name IN ('章节管理', '作业管理', '上机练习', '考试管理', '上机考试')
  AND child.id IS NULL;

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT CONCAT('menu:', menu.id), CONCAT('菜单:', menu.menu_name), 'MENU', menu.id, 0, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM sys_menu menu
WHERE menu.menu_path IN ('/chapters', '/assignments/manage', '/exam/questions', '/exam/list',
                         '/my-exam', '/exam/records', '/exam/statistics', '/exam/manage', '/exam/files')
  AND NOT EXISTS (
      SELECT 1 FROM permission existing WHERE existing.code = CONCAT('menu:', menu.id)
  );

INSERT INTO role_permission (role_id, permission_id)
SELECT super_admin_role.id, menu_permission.id
FROM `role` super_admin_role
JOIN permission menu_permission
  ON menu_permission.code IN (
      SELECT CONCAT('menu:', menu.id) FROM sys_menu menu
      WHERE menu.menu_path IN ('/chapters', '/assignments/manage', '/exam/questions', '/exam/list',
                               '/my-exam', '/exam/records', '/exam/statistics', '/exam/manage', '/exam/files')
  )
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
JOIN (
    SELECT '/assignments/manage' AS menu_path, 'edu:assignment:list' AS permission_code
    UNION ALL SELECT '/exam/questions', 'exam:question:list'
    UNION ALL SELECT '/exam/list', 'exam:list'
    UNION ALL SELECT '/my-exam', 'exam:take'
    UNION ALL SELECT '/exam/records', 'exam:record:list'
    UNION ALL SELECT '/exam/statistics', 'exam:record:list'
    UNION ALL SELECT '/exam/manage', 'exam:paper:list'
    UNION ALL SELECT '/exam/files', 'exam:file:list'
    UNION ALL SELECT '/chapters', 'chapter:list'
) menu_grant ON menu_grant.permission_code = business_permission.code
JOIN sys_menu menu ON menu.menu_path = menu_grant.menu_path
JOIN permission menu_permission
  ON menu_permission.code = CONCAT('menu:', menu.id)
WHERE NOT EXISTS (
    SELECT 1 FROM role_permission existing
    WHERE existing.role_id = business_grant.role_id
      AND existing.permission_id = menu_permission.id
);
