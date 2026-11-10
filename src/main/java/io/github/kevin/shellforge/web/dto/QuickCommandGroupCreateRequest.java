package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/** 创建快速命令分组请求。 */
@Getter
@Setter
public class QuickCommandGroupCreateRequest {

    @NotBlank(message = "分组名称不能为空")
    private String name;

    private String description;

    private Integer sort;

    private Integer status = 1;
}
