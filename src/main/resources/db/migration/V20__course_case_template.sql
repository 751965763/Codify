-- V20：课程案例模板（一课一套，模板文件随课程存储）。
-- 教师维护默认代码文件，学生首次进入工作区时按模板落盘；模板更新不回填已存在的工作区。
CREATE TABLE IF NOT EXISTS `edu_course_template` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `course_id` BIGINT NOT NULL COMMENT '课程 ID（一课一套模板）',
    `entry_path` VARCHAR(255) NOT NULL DEFAULT 'index.html' COMMENT '进入工作区默认打开的文件',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1=启用（首次进入按模板播种）0=停用（回退内置模板）',
    `file_count` INT NOT NULL DEFAULT 0 COMMENT '文件数（与文件表同事务重算）',
    `total_bytes` BIGINT NOT NULL DEFAULT 0 COMMENT '文件总字节（与文件表同事务重算）',
    `created_by` BIGINT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_course_template_course` (`course_id`),
    KEY `idx_course_template_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='课程案例模板（一课一套，学生首次进入工作区的默认代码）';

-- 模板文件：内容随记录存储（与课程同生命周期，备份与迁移一致），
-- 避免依赖未持久化的容器目录或对象存储回退目录。
CREATE TABLE IF NOT EXISTS `edu_course_template_file` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `template_id` BIGINT NOT NULL COMMENT '所属模板（edu_course_template.id）',
    `file_path` VARCHAR(255) NOT NULL COMMENT '规范化相对路径（/ 分隔，无 .. 与隐藏段）',
    `content` LONGBLOB NOT NULL COMMENT '文件字节（UTF-8 文本或二进制资源）',
    `size_bytes` INT NOT NULL DEFAULT 0,
    `is_binary` TINYINT NOT NULL DEFAULT 0 COMMENT '1=二进制资源（编辑器只读，仅供下载）',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_course_template_file_path` (`template_id`, `file_path`),
    CONSTRAINT `fk_course_template_file_template` FOREIGN KEY (`template_id`)
        REFERENCES `edu_course_template` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='课程案例模板文件';

-- ---- 菜单与权限种子（幂等，模式与 V15/V18 一致，角色一律按 code 解析） ----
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

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, '课程案例模板', '/course-templates', 'codify/course_template/index',
       @course_activity_module_id, 15, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_path = '/course-templates');

SET @course_template_menu_id = (
    SELECT id FROM sys_menu WHERE menu_path = '/course-templates' ORDER BY id LIMIT 1
);

UPDATE sys_menu
SET menu_name = '课程案例模板', component = 'codify/course_template/index',
    parent_id = @course_activity_module_id, sort = 15, status = 1
WHERE id = @course_template_menu_id;

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT CONCAT('menu:', @course_template_menu_id), '菜单:课程案例模板', 'MENU',
       @course_template_menu_id, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE @course_template_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM permission existing
      WHERE existing.code = CONCAT('menu:', @course_template_menu_id));

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT code_seed.code, code_seed.name, 'BUTTON', @course_template_menu_id, code_seed.sort, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (
    SELECT 'edu:course-template:list' AS code, '查看课程案例模板' AS name, 10 AS sort
    UNION ALL SELECT 'edu:course-template:add', '新增课程案例模板', 20
    UNION ALL SELECT 'edu:course-template:update', '修改课程案例模板', 30
    UNION ALL SELECT 'edu:course-template:delete', '删除课程案例模板', 40
) code_seed
WHERE @course_template_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM permission existing WHERE existing.code = code_seed.code);

-- 超级管理员与任课教师可见并可维护；学生不授予任何模板管理权限。
INSERT INTO role_permission (role_id, permission_id)
SELECT managed_role.id, granted_permission.id
FROM `role` managed_role
JOIN permission granted_permission
  ON granted_permission.code IN (
      CONCAT('menu:', @course_template_menu_id),
      'edu:course-template:list', 'edu:course-template:add',
      'edu:course-template:update', 'edu:course-template:delete'
  )
WHERE managed_role.code IN ('super-admin', 'teacher')
  AND @course_template_menu_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM role_permission existing
      WHERE existing.role_id = managed_role.id
        AND existing.permission_id = granted_permission.id
  );
