package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 组卷条目请求：PUT /api/exams/{id}/questions 的列表元素。
 */
@Getter
@Setter
public class ExamQuestionRefItemRequest {

    @NotNull(message = "题目ID不能为空")
    private Long questionId;

    /** 卷内题号顺序 */
    private Integer sortNo;

    /** 本题分值（覆盖题目默认分值） */
    @NotNull(message = "分值不能为空")
    @Min(value = 1, message = "分值至少为 1")
    private Integer score;
}
