package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 教师改分请求：POST /api/exam-records/{id}/adjust-score。
 */
@Getter
@Setter
public class ScoreAdjustRequest {

    @NotNull(message = "新分数不能为空")
    @Min(value = 0, message = "新分数不能为负数")
    private Integer newScore;

    /** 改分批注（可空） */
    private String comment;
}
