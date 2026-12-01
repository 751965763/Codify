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
 * 课程案例模板实体（一课一套，学生首次进入工作区时的默认代码）。
 *
 * <p>停用（{@code status = 0}）后课程回退内置模板；文件明细见
 * {@link EduCourseTemplateFile}。
 */
@Getter
@Setter
@TableName("edu_course_template")
public class EduCourseTemplate implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("course_id")
    private Long courseId;

    /** 进入工作区默认打开的文件（须是模板内的某个 file_path）。 */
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
