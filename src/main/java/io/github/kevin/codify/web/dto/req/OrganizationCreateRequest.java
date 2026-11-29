package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建组织请求体。
 */
@Getter
@Setter
public class OrganizationCreateRequest {

    @NotBlank(message = "组织名称不能为空")
    private String name;

    @NotBlank(message = "组织编码不能为空")
    private String code;

    private String description;

    private Integer status = 1;
}
