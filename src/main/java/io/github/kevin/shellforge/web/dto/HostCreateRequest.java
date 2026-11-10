package io.github.kevin.shellforge.web.dto;

import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.validation.IpAddress;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建主机请求体。
 */
@Getter
@Setter
public class HostCreateRequest {

    /** 名称（可选） */
    private String name;

    @NotBlank(message = "IP 不能为空")
    @IpAddress(message = "IP 地址格式不合法")
    private String ip;

    @NotNull(message = "端口不能为空")
    @Min(1)
    @Max(65535)
    private Integer port;

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotNull(message = "认证方式不能为空")
    private AuthType authType;

    /** 密码（PASSWORD 时必填） */
    private String password;

    /** 私钥内容（KEY 时必填） */
    private String privateKey;

    /** 私钥口令（可选） */
    private String passphrase;

    private boolean enabled = true;

    /** 所属主机分组 ID（可空=未分组）。 */
    private Long groupId;

    @AssertTrue(message = "密码认证方式下必须填写密码")
    private boolean isPasswordRequired() {
        if (authType == AuthType.PASSWORD) {
            return password != null && !password.isBlank();
        }
        return true;
    }

    @AssertTrue(message = "密钥认证方式下必须填写私钥")
    private boolean isPrivateKeyRequired() {
        if (authType == AuthType.KEY) {
            return privateKey != null && !privateKey.isBlank();
        }
        return true;
    }
}
