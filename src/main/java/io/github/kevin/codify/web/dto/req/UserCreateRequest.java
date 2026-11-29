package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建用户请求体。密码使用 BCrypt 加密存储（见 {@code UserServiceImpl}）。
 */
@Getter
@Setter
public class UserCreateRequest {

    @NotBlank(message = "用户名不能为空")
    private String username;

    private String nickname;

    @NotBlank(message = "密码不能为空")
    private String password;

    private Integer status = 1;

    private String email;

    private String phone;

    /** 所属组织ID（可选，软关联 organization.id） */
    private Long orgId;
}
