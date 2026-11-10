package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试-题目关联实体，对应数据库表 {@code exam_question_ref}。
 *
 * <p>组卷时把题目的 title/name/题型/参考答案<b>快照</b>进 {@code snapshot}（JSON），
 * 保证题目后续被编辑/删除时历史成绩仍可追溯（PRD 待确认 #7）。
 */
@Getter
@Setter
@TableName("exam_question_ref")
public class ExamQuestionRef {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("exam_id")
    private Long examId;

    @TableField("question_id")
    private Long questionId;

    /** 卷内题号顺序（升序） */
    @TableField("sort_no")
    private Integer sortNo;

    /** 本题分值 */
    @TableField("score")
    private Integer score;

    /** 题目快照 JSON：{title,name,questionType,referenceAnswer?,objectiveContent?} */
    @TableField("snapshot")
    private String snapshot;
}
