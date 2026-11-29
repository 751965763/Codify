package io.github.kevin.codify.web.dto.req;

import io.github.kevin.codify.web.dto.req.BrowserErrorItem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Browser error batch request. */
@Getter
@Setter
public class BrowserErrorReportRequest {
    @NotNull(message = "workspaceId 不能为空")
    private Long workspaceId;

    @NotEmpty(message = "错误条目不能为空")
    @Valid
    private List<BrowserErrorItem> items;
}
