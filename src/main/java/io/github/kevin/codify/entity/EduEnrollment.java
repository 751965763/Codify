package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 选课关系实体（SRS edu_enrollment）。
 */
@Getter
@Setter
@TableName("edu_enrollment")
public class EduEnrollment {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("course_id")
    private Long courseId;

    @TableField("class_id")
    private Long classId;

    @TableField("user_id")
    private Long userId;

    /** 选课时间：不依赖审计填充器（仅覆盖 created_at/updated_at），写入方显式赋值。 */
    @TableField("enrolled_at")
    private LocalDateTime enrolledAt;
}
