package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 小组评分成员快照（G3）：只记录评分当时「已提交」的成员，调组或补交不改写历史。 */
@Getter
@Setter
@TableName("edu_group_grade_member")
public class EduGroupGradeMember {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属小组评分。 */
    @TableField("group_grade_id")
    private Long groupGradeId;

    /** 获得该成绩的学生。 */
    @TableField("user_id")
    private Long userId;

    /** 评分依据的提交单。 */
    @TableField("submission_id")
    private Long submissionId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
