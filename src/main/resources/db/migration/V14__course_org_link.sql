-- =============================================================================
-- V14：课程与组织关联
-- 课程关联组织后，组织内用户自动成为该课程学生（写入 edu_enrollment）。
-- 关联关系独立于班级：组织用户落入选课表时 class_id 为空，可后续编班。
-- 参照 exam_org 的扁平组织多选模型（组织无父子树）。
-- =============================================================================
CREATE TABLE IF NOT EXISTS `course_org` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '关联ID',
  `course_id` bigint NOT NULL COMMENT '课程ID',
  `org_id` bigint NOT NULL COMMENT '组织ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关联时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_org` (`course_id`, `org_id`),
  KEY `idx_course_org_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程-组织关联（组织用户自动选课）';
