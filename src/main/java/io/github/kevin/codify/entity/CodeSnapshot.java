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
 * 代码快照实体（SRS code_snapshot）。
 *
 * <p>类型：AUTO 服务端 30 秒增量（git 提交承载，无归档包）；MANUAL 手动命名；
 * SUBMIT 作业提交归档（全量 zip 入 MinIO）；GUARD 回滚前自动保护快照。
 */
@Getter
@Setter
@TableName("code_snapshot")
public class CodeSnapshot {

    public static final String TYPE_AUTO = "AUTO";
    public static final String TYPE_MANUAL = "MANUAL";
    public static final String TYPE_SUBMIT = "SUBMIT";
    public static final String TYPE_GUARD = "GUARD";

    public static final String ARCHIVE_NONE = "NONE";
    public static final String ARCHIVE_PENDING = "PENDING";
    public static final String ARCHIVE_DONE = "DONE";
    public static final String ARCHIVE_FAILED = "FAILED";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("workspace_id")
    private Long workspaceId;

    @TableField("type")
    private String type;

    @TableField("label")
    private String label;

    @TableField("storage_key")
    private String storageKey;

    @TableField("archive_status")
    private String archiveStatus = ARCHIVE_NONE;

    @TableField("archive_fail_reason")
    private String archiveFailReason;

    @TableField("git_commit")
    private String gitCommit;

    @TableField("file_count")
    private Integer fileCount = 0;

    @TableField("size_bytes")
    private Long sizeBytes = 0L;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
