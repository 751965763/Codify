package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Request to create a named workspace snapshot. */
@Getter
@Setter
public class SnapshotCreateRequest {
    @NotNull(message = "工作区 ID 不能为空")
    private Long workspaceId;

    @NotBlank(message = "快照名称不能为空")
    private String label;
}
