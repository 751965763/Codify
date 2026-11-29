package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/**
 * 考试-题目关联 DTO（卷内题目）。
 */
@Getter
@Setter
public class ExamQuestionRefDTO {

    private Long id;
    private Long examId;
    private Long questionId;
    /** 卷内题号顺序 */
    private Integer sortNo;
    /** 本题分值 */
    private Integer score;
    /** 组卷时题目快照 JSON（原样透出） */
    private String snapshot;

    /** 回填：题目名称 */
    private String questionName;
    /** 回填：题目要求 */
    private String questionTitle;
    /** 回填：题目类型 HANDS_ON / OBJECTIVE */
    private String questionType;
    /** 回填：题目难度 */
    private String questionDifficulty;
}
