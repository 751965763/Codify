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
 * 作业定义实体（SRS edu_assignment，FR-05-01）。
 */
@Getter
@Setter
@TableName("edu_assignment")
public class EduAssignment {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("course_id")
    private Long courseId;

    @TableField("title")
    private String title;

    @TableField("description")
    private String description;

    /** 初始模板路径（空 = 沿用课程模板）。 */
    @TableField("template_path")
    private String templatePath;

    @TableField("cdn_allowlist")
    private String cdnAllowlist;

    @TableField("deadline")
    private LocalDateTime deadline;

    @TableField("allow_late")
    private Integer allowLate = 0;

    @TableField("max_attempts")
    private Integer maxAttempts = 3;

    @TableField("engineering_mode")
    private Integer engineeringMode = 0;

    @TableField("status")
    private Integer status = 1;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
