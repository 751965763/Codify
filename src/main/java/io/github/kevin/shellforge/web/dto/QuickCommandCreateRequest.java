package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** 创建快速命令请求。 */
@Getter
@Setter
public class QuickCommandCreateRequest {

    @NotNull(message = "所属分组不能为空")
    private Long groupId;

    @NotBlank(message = "命令名称不能为空")
    private String name;

    @NotBlank(message = "命令内容不能为空")
    private String content;

    private Integer sort;

    private Integer status = 1;
}
