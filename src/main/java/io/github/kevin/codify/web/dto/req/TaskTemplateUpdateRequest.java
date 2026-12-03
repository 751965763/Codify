package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 更新作业 / 上机题代码模板（入口文件与启用状态）。 */
@Getter
@Setter
public class TaskTemplateUpdateRequest {

    @Size(max = 255, message = "入口文件路径过长")
    private String entryPath;

    @Min(value = 0, message = "状态只能为 0 或 1")
    @Max(value = 1, message = "状态只能为 0 或 1")
    private Integer status;
}
