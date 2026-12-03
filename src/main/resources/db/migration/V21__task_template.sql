-- V21：作业 / 上机题代码模板（owner_type + owner_id 区分对象）。
-- 教师维护作业（ASSIGNMENT）或上机题（QUESTION）的代码模板；学生进入工作区时按需播种到子目录。
-- 菜单与权限码复用课程案例模板（edu:course-template:list/add/update/delete），不新增菜单、不新增权限码。
CREATE TABLE IF NOT EXISTS `edu_task_template` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `owner_type` VARCHAR(16) NOT NULL COMMENT 'ASSIGNMENT / QUESTION',
  `owner_id` BIGINT NOT NULL COMMENT '作业ID 或 题目ID',
  `entry_path` VARCHAR(255) NOT NULL DEFAULT 'index.html',
  `status` TINYINT NOT NULL DEFAULT 1,
  `file_count` INT NOT NULL DEFAULT 0,
  `total_bytes` BIGINT NOT NULL DEFAULT 0,
  `created_by` BIGINT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_template_owner` (`owner_type`, `owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `edu_task_template_file` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `template_id` BIGINT NOT NULL,
  `file_path` VARCHAR(255) NOT NULL,
  `content` LONGBLOB NOT NULL,
  `size_bytes` INT NOT NULL DEFAULT 0,
  `is_binary` TINYINT NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_template_file_path` (`template_id`, `file_path`),
  CONSTRAINT `fk_task_template_file` FOREIGN KEY (`template_id`)
    REFERENCES `edu_task_template` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
