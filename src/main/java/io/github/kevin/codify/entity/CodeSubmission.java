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
 * 作业提交实体（SRS code_submission）：默认以最后一次有效提交为评分依据（FR-05-06）。
 */
@Getter
@Setter
@TableName("code_submission")
public class CodeSubmission {

    public static final String STATUS_SUBMITTED = "SUBMITTED";
    public static final String STATUS_LATE = "LATE";
    public static final String SYNC_PENDING = "PENDING";
    public static final String SYNC_SYNCED = "SYNCED";
    public static final String SYNC_FAILED = "FAILED";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("assignment_id")
    private Long assignmentId;

    @TableField("workspace_id")
    private Long workspaceId;

    @TableField("student_id")
    private Long studentId;

    /** 提交时所属小组（V22 扩列，G2 写入快照；小组评分以该快照为准，不随调组改变）。 */
    @TableField("group_id")
    private Long groupId;

    @TableField("snapshot_id")
    private Long snapshotId;

    @TableField("attempt_no")
    private Integer attemptNo;

    @TableField("git_commit")
    private String gitCommit;

    @TableField("status")
    private String status = STATUS_SUBMITTED;

    @TableField("late_reason")
    private String lateReason;

    @TableField("score")
    private Integer score;

    @TableField("comment")
    private String comment;

    @TableField("graded_by")
    private Long gradedBy;

    @TableField(value = "submitted_at", fill = FieldFill.INSERT)
    private LocalDateTime submittedAt;

    @TableField("graded_at")
    private LocalDateTime gradedAt;

    /** 分数来源（G3）：GROUP=小组分，INDIVIDUAL=个人评分覆盖；null 表示未评分。 */
    @TableField("score_source")
    private String scoreSource;

    @TableField("sync_status")
    private String syncStatus = SYNC_PENDING;

    @TableField("sync_fail_reason")
    private String syncFailReason;

    @TableField("synced_at")
    private LocalDateTime syncedAt;
}
