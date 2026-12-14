package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** 设置小组组长请求。 */
@Getter
@Setter
public class GroupLeaderRequest {

    @NotNull(message = "组长用户不能为空")
    private Long userId;
}
