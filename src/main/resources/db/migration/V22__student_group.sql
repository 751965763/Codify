-- V22：学生分组（G1）。
-- 课程内建组、成员管理、组长设置；同一课程内一名学生只能属于一个小组（uk_edu_group_course_user）。
-- 作业发布范围、小组评分在 G2/G3 接入，本版先建表，避免后续迁移改动已完成表结构。
CREATE TABLE IF NOT EXISTS `edu_group` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `course_id` BIGINT NOT NULL COMMENT '所属课程',
    `class_id` BIGINT NULL COMMENT '所属班级（空=课程内跨班分组）',
    `name` VARCHAR(64) NOT NULL COMMENT '小组名称',
    `description` VARCHAR(255) NULL COMMENT '小组说明',
    `leader_user_id` BIGINT NULL COMMENT '组长（须为组内成员）',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1 启用 0 归档',
    `created_by` BIGINT NULL COMMENT '创建人',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_edu_group_course_name` (`course_id`, `name`),
    KEY `idx_edu_group_course_status` (`course_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='学生小组（同一课程内一人一组）';

CREATE TABLE IF NOT EXISTS `edu_group_member` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `group_id` BIGINT NOT NULL COMMENT '所属小组',
    `course_id` BIGINT NOT NULL COMMENT '冗余课程ID，用于「一人一组」唯一约束',
    `user_id` BIGINT NOT NULL COMMENT '学生用户',
    `member_role` VARCHAR(16) NOT NULL DEFAULT 'MEMBER' COMMENT 'LEADER 组长 / MEMBER 组员',
    `joined_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_edu_group_member` (`group_id`, `user_id`),
    UNIQUE KEY `uk_edu_group_course_user` (`course_id`, `user_id`),
    KEY `idx_edu_group_member_user` (`user_id`),
    KEY `idx_edu_group_member_course` (`course_id`),
    CONSTRAINT `fk_edu_group_member_group` FOREIGN KEY (`group_id`)
        REFERENCES `edu_group` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='小组成员';

-- 作业发布范围：无记录 = 全课程可见（兼容存量作业，G2 接入读写）。
CREATE TABLE IF NOT EXISTS `edu_assignment_target` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `assignment_id` BIGINT NOT NULL COMMENT '作业',
    `target_type` VARCHAR(16) NOT NULL COMMENT 'CLASS / GROUP / STUDENT',
    `target_id` BIGINT NOT NULL COMMENT '班级ID / 小组ID / 学生用户ID',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_edu_assignment_target` (`assignment_id`, `target_type`, `target_id`),
    KEY `idx_edu_assignment_target_assignment` (`assignment_id`),
    KEY `idx_edu_assignment_target_lookup` (`target_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='作业发布范围';

-- 作业小组评分（G3 接入）：一次评分对组内「评分时已提交」成员生效。
CREATE TABLE IF NOT EXISTS `edu_group_grade` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `assignment_id` BIGINT NOT NULL COMMENT '作业',
    `group_id` BIGINT NOT NULL COMMENT '小组',
    `score` INT NULL COMMENT '成绩 0-100',
    `comment` VARCHAR(1024) NULL COMMENT '教师评语',
    `graded_by` BIGINT NULL COMMENT '评分教师',
    `graded_at` DATETIME NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_edu_group_grade` (`assignment_id`, `group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='作业小组评分';

-- 小组评分成员快照：只记录评分时「已提交」的成员，调组或补交不改写已评历史。
CREATE TABLE IF NOT EXISTS `edu_group_grade_member` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `group_grade_id` BIGINT NOT NULL COMMENT '小组评分',
    `user_id` BIGINT NOT NULL COMMENT '获得该成绩的学生',
    `submission_id` BIGINT NOT NULL COMMENT '评分依据的提交单',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_edu_group_grade_member` (`group_grade_id`, `user_id`),
    KEY `idx_edu_group_grade_member_user` (`user_id`),
    CONSTRAINT `fk_edu_group_grade_member_grade` FOREIGN KEY (`group_grade_id`)
        REFERENCES `edu_group_grade` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='小组评分成员快照';

-- 提交单扩列：记录提交时所属小组（快照）与个人评分覆盖标记。
-- 不写 AFTER：简化版建表脚本走 execIgnore 时会静默吞掉列定位异常。
ALTER TABLE `code_submission`
    ADD COLUMN `group_id` BIGINT NULL COMMENT '提交时所属小组（快照）',
    ADD COLUMN `score_source` VARCHAR(16) NULL COMMENT 'INDIVIDUAL=个人评分覆盖小组分；NULL=未单独评分',
    ADD KEY `idx_sub_assignment_group` (`assignment_id`, `group_id`);

-- ---- 菜单与权限种子（幂等，模式与 V15/V20 一致，角色一律按 code 解析） ----
INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT '课程活动', 'lucide:calendar-check', NULL, NULL, 'BasicLayout', 0, 4, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu
    WHERE module_name = '课程活动' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
);

SET @student_group_module_id = (
    SELECT id FROM sys_menu
    WHERE module_name = '课程活动' AND (parent_id IS NULL OR parent_id = 0) AND menu_path IS NULL
    ORDER BY id LIMIT 1
);

INSERT INTO sys_menu
    (module_name, module_icon, menu_name, menu_path, component, parent_id, sort, status, created_at, updated_at)
SELECT NULL, NULL, '学生分组', '/student-groups', 'codify/group/manage/index',
       @student_group_module_id, 5, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_path = '/student-groups');

SET @student_group_menu_id = (
    SELECT id FROM sys_menu WHERE menu_path = '/student-groups' ORDER BY id LIMIT 1
);

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT CONCAT('menu:', @student_group_menu_id), '菜单:学生分组', 'MENU',
       @student_group_menu_id, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM DUAL
WHERE @student_group_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM permission existing
      WHERE existing.code = CONCAT('menu:', @student_group_menu_id));

INSERT INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT code_seed.code, code_seed.name, 'BUTTON', @student_group_menu_id, code_seed.sort, 1,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (
    SELECT 'edu:group:list' AS code, '查看学生分组' AS name, 10 AS sort
    UNION ALL SELECT 'edu:group:add', '新增学生分组', 20
    UNION ALL SELECT 'edu:group:edit', '修改学生分组', 30
    UNION ALL SELECT 'edu:group:remove', '删除学生分组', 40
    UNION ALL SELECT 'edu:group:member:add', '添加小组成员', 50
    UNION ALL SELECT 'edu:group:member:remove', '移除小组成员', 60
) code_seed
WHERE @student_group_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM permission existing WHERE existing.code = code_seed.code);

-- 超级管理员与任课教师可维护；学生不授予分组管理权限。
INSERT INTO role_permission (role_id, permission_id)
SELECT managed_role.id, granted_permission.id
FROM `role` managed_role
JOIN permission granted_permission
  ON granted_permission.code IN (
      CONCAT('menu:', @student_group_menu_id),
      'edu:group:list', 'edu:group:add', 'edu:group:edit', 'edu:group:remove',
      'edu:group:member:add', 'edu:group:member:remove'
  )
WHERE managed_role.code IN ('super-admin', 'teacher')
  AND @student_group_menu_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM role_permission existing
      WHERE existing.role_id = managed_role.id
        AND existing.permission_id = granted_permission.id
  );
