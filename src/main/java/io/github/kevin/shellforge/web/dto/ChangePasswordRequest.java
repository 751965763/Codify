package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 修改当前登录用户密码请求体。
 *
 * <p>旧密码用于校验本人身份；新密码长度 6-64 位，由服务端 BCrypt 加密后存储。
 */
@Getter
@Setter
public class ChangePasswordRequest {

    @NotBlank(message = "旧密码不能为空")
    private String oldPassword;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "新密码长度需在 6-64 位之间")
    private String newPassword;
}
