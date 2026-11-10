package io.github.kevin.shellforge.web.dto;

import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.validation.IpAddress;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;

/**
 * 更新主机请求体（部分更新，字段均可为空）。
 */
@Getter
@Setter
public class HostUpdateRequest {

    private String name;

    @IpAddress(message = "IP 地址格式不合法")
    private String ip;

    private Integer port;

    private String username;

    private AuthType authType;

    private String password;

    private String privateKey;

    private String passphrase;

    private Boolean enabled;

    /** 所属主机分组 ID（可选；为空表示保持原值不变）。 */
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
