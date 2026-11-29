package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 求助单实体（SRS help_request）：掩码上下文归档为冻结现场。
 */
@Getter
@Setter
@TableName("help_request")
public class HelpRequest {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("workspace_id")
    private Long workspaceId;

    @TableField("student_id")
    private Long studentId;

    @TableField("course_id")
    private Long courseId;

    @TableField("snapshot_id")
    private Long snapshotId;

    @TableField("title")
    private String title;

    @TableField("description")
    private String description;

    @TableField("error_tags")
    private String errorTags;

    @TableField("status")
    private String status;

    @TableField("assignee_id")
    private Long assigneeId;

    @TableField("archive_key")
    private String archiveKey;

    @TableField("archive_status")
    private String archiveStatus;

    @TableField("page_capture_key")
    private String pageCaptureKey;

    @TableField("dom_digest")
    private String domDigest;

    @TableField("viewport")
    private String viewport;

    @TableField("context_json")
    private String contextJson;

    @TableField("masked_count")
    private Integer maskedCount;

    @TableField("excluded_count")
    private Integer excludedCount;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
