package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 作业小组评分（G3）：一个作业内每个小组最多一条有效评分记录。 */
@Getter
@Setter
@TableName("edu_group_grade")
public class EduGroupGrade {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 作业 ID。 */
    @TableField("assignment_id")
    private Long assignmentId;

    /** 小组 ID。 */
    @TableField("group_id")
    private Long groupId;

    /** 小组分 0-100。 */
    private Integer score;

    /** 教师评语。 */
    private String comment;

    /** 评分教师。 */
    @TableField("graded_by")
    private Long gradedBy;

    /** 评分时间。 */
    @TableField("graded_at")
    private LocalDateTime gradedAt;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
