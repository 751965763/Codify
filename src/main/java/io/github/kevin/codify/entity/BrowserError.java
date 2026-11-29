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
 * 浏览器错误实体（SRS browser_error）：预览页注入脚本采集，
 * Sprint 5 求助单按 snapshot 引用；Sprint 2 先落库演示采集管道。
 */
@Getter
@Setter
@TableName("browser_error")
public class BrowserError {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("workspace_id")
    private Long workspaceId;

    @TableField("snapshot_id")
    private Long snapshotId;

    /** error / rejection / console / request。 */
    @TableField("type")
    private String type;

    @TableField("message")
    private String message;

    @TableField("file_path")
    private String filePath;

    @TableField("line_no")
    private Integer lineNo;

    @TableField("level")
    private String level = "error";

    @TableField("captured_at")
    private LocalDateTime capturedAt;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
