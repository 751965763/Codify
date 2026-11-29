package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StartPracticeRequest {

    @NotNull(message = "题目 ID 不能为空")
    private Long questionId;

    @NotNull(message = "主机 ID 不能为空")
    private Long hostId;

    private Long practiceSessionId;
}
