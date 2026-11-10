package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** 标记完成请求。 */
@Getter
@Setter
public class LearningCompleteRequest {

    @NotNull(message = "学习记录ID不能为空")
    private Long recordId;

    /** 内容是否超出容器、需要滚动才能读完（null/false = 无需滚动）。 */
    private Boolean scrollRequired;

    /** 用户是否已滚动到内容底部。 */
    private Boolean readToBottom;
}
