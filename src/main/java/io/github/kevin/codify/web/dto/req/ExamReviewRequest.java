package io.github.kevin.codify.web.dto.req;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试批阅请求：POST /api/exam-sessions/{sessionId}/review。
 */
@Getter
@Setter
public class ExamReviewRequest {

    /** 逐题批阅条目 */
    @NotNull(message = "批阅答案不能为空")
    @Valid
    private List<ReviewAnswerItem> answers;

    /** 总评语 */
    private String reviewComment;

    /**
     * 单题批阅条目。
     */
    @Getter
    @Setter
    public static class ReviewAnswerItem {

        @NotNull(message = "作答ID不能为空")
        private Long answerId;

        /** 教师批阅分 */
        private Integer manualScore;

        /** 教师评语 */
        private String manualComment;
    }
}
