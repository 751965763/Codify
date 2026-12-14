-- V23：作业附件（V1.3）。
-- 提交仍以「代码快照」为必要条件，附件只是可选的说明文档，不改 code_submission 结构。
-- submission_id 为空表示「已上传、待提交」的临时态；提交事务内回填，之后冻结。
CREATE TABLE IF NOT EXISTS `edu_submission_attachment` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `assignment_id` BIGINT NOT NULL COMMENT '所属作业',
    `submission_id` BIGINT NULL COMMENT '绑定的提交单；NULL=已上传未提交（临时态）',
    `uploader_id` BIGINT NOT NULL COMMENT '上传人（学生）',
    `file_name` VARCHAR(255) NOT NULL COMMENT '原始文件名，仅用于展示与下载',
    `stored_path` VARCHAR(512) NOT NULL COMMENT '相对附件根目录的存储路径 yyyyMM/uuid.ext',
    `extension` VARCHAR(16) NOT NULL COMMENT '小写扩展名（不含点）',
    `preview_kind` VARCHAR(16) NOT NULL COMMENT 'DOCX/PDF/IMAGE/MARKDOWN/TEXT/OTHER',
    `content_type` VARCHAR(128) NOT NULL COMMENT '服务端判定的响应类型',
    `size_bytes` BIGINT NOT NULL COMMENT '文件字节数',
    `sha256` CHAR(64) NOT NULL COMMENT '内容摘要，用于完整性校验',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_esa_submission` (`submission_id`),
    KEY `idx_esa_uploader` (`uploader_id`, `submission_id`),
    KEY `idx_esa_assignment` (`assignment_id`),
    KEY `idx_esa_temp` (`submission_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='作业提交附件（代码提交的可选说明文档）';
