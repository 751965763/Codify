package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机题目与组织的关联实体，对应数据库表 {@code exam_question_org}。
 *
 * <p>当题目 {@code visible_scope = 'ORGANIZATION'} 时，
 * 此表记录哪些组织可以看到该题目。
 */
@Getter
@Setter
@TableName("exam_question_org")
public class ExamQuestionOrg {

    @TableField("exam_question_id")
    private Long examQuestionId;

    @TableField("org_id")
    private Long orgId;
}
