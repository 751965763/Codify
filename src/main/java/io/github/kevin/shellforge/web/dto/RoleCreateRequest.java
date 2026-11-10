package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建角色请求体。
 */
@Getter
@Setter
public class RoleCreateRequest {

    @NotBlank(message = "角色名不能为空")
    private String name;

    @NotBlank(message = "角色编码不能为空")
    private String code;

    private String description;

    private Integer status = 1;
}
