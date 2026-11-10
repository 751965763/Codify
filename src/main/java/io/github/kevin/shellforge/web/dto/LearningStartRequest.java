package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** 开始/续学请求。 */
@Getter
@Setter
public class LearningStartRequest {

    @NotNull(message = "卡片ID不能为空")
    private Long cardId;
}
