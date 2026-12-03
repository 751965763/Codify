package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.github.kevin.codify.common.HasAudit;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 作业 / 上机题代码模板（同一对象唯一一套）。
 *
 * <p>以 {@code ownerType + ownerId} 定位对象：ASSIGNMENT 为作业 ID，QUESTION 为题目 ID。
 * 停用（{@code status = 0}）后不再向工作区播种；文件明细见 {@link EduTaskTemplateFile}。
 */
@Getter
@Setter
@TableName("edu_task_template")
public class EduTaskTemplate implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 对象类型：ASSIGNMENT / QUESTION。 */
    @TableField("owner_type")
    private String ownerType;

    /** 对象 ID：作业 ID 或题目 ID。 */
    @TableField("owner_id")
    private Long ownerId;

    /** 进入工作区子目录默认打开的文件（须是模板内的某个 file_path）。 */
    @TableField("entry_path")
    private String entryPath;

    @TableField("status")
    private Integer status = 1;

    /** 文件数与总字节，每次文件变更后由 SQL 汇总回写。 */
    @TableField("file_count")
    private Integer fileCount = 0;

    @TableField("total_bytes")
    private Long totalBytes = 0L;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
