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
 * 工作空间实体（SRS ws_workspace：V1.1 命名空间模型，非容器）。
 */
@Getter
@Setter
@TableName("ws_workspace")
public class Workspace {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("course_id")
    private Long courseId;

    /** 隔离标识：c{courseId}-u{userId}，同时是预览子域前缀。 */
    @TableField("namespace")
    private String namespace;

    /** 服务端目录（相对 workspace.base-dir）。 */
    @TableField("dir_path")
    private String dirPath;

    /** 预览子域完整地址。 */
    @TableField("preview_domain")
    private String previewDomain;

    /** static 静态预览 / ondemand 按需容器（FR-03A，默认关闭）。 */
    @TableField("runtime_mode")
    private String runtimeMode = "static";

    @TableField("size_bytes")
    private Long sizeBytes = 0L;

    @TableField("last_active_at")
    private LocalDateTime lastActiveAt;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
