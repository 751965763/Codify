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
 * 学生小组（V22，G1）。
 *
 * <p>按课程建组，同一课程内一名学生只能属于一个小组（成员表唯一键约束）。
 * 小组只作为作业发布与评分的维度，不共享工作区；归档用 {@code status = 0}。
 */
@Getter
@Setter
@TableName("edu_group")
public class EduGroup {

    public static final int STATUS_ACTIVE = 1;
    public static final int STATUS_ARCHIVED = 0;

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("course_id")
    private Long courseId;

    /** 所属班级（空 = 课程内跨班分组）。 */
    @TableField("class_id")
    private Long classId;

    @TableField("name")
    private String name;

    @TableField("description")
    private String description;

    /** 组长（须为组内成员，冗余便于列表展示）。 */
    @TableField("leader_user_id")
    private Long leaderUserId;

    @TableField("status")
    private Integer status = STATUS_ACTIVE;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
