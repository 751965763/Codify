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
 * 作业发布范围（V22 建表，G2 接入读写）。
 *
 * <p>无记录表示「全课程可见」，用于兼容存量作业（V1.2 口径 R1）；
 * 有记录时学生须命中班级、小组或学生三者之一才可见并可提交。
 */
@Getter
@Setter
@TableName("edu_assignment_target")
public class EduAssignmentTarget {

    public static final String TYPE_CLASS = "CLASS";
    public static final String TYPE_GROUP = "GROUP";
    public static final String TYPE_STUDENT = "STUDENT";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("assignment_id")
    private Long assignmentId;

    @TableField("target_type")
    private String targetType;

    @TableField("target_id")
    private Long targetId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
