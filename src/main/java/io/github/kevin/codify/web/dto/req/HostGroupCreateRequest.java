package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/** 创建主机分组请求。 */
@Getter
@Setter
public class HostGroupCreateRequest {

    @NotBlank(message = "分组名称不能为空")
    private String name;

    private String description;

    private Long parentId;

    private Integer sort;

    private Integer status = 1;
}
