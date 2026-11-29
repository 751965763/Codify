package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 管理员从受信任渠道取得服务端公钥后的显式登记/轮换请求。 */
@Getter
@Setter
public class SshKnownHostRequest {

    @NotBlank(message = "主机地址不能为空")
    @Size(max = 253, message = "主机地址过长")
    @Pattern(regexp = "^[A-Za-z0-9_.:-]+$", message = "主机地址格式不合法")
    private String host;

    @NotNull(message = "端口不能为空")
    @Min(value = 1, message = "端口必须在 1..65535 之间")
    @Max(value = 65535, message = "端口必须在 1..65535 之间")
    private Integer port;

    @NotBlank(message = "主机密钥算法不能为空")
    @Size(max = 64, message = "主机密钥算法过长")
    @Pattern(regexp = "^ssh-[A-Za-z0-9-]+$", message = "主机密钥算法格式不合法")
    private String algorithm;

    /** 服务端主机公钥（Base64 wire format），不是用户登录私钥。 */
    @NotBlank(message = "主机公钥不能为空")
    @Size(max = 16384, message = "主机公钥过长")
    private String publicKeyBase64;

    /** 轮换/删除时提供当前已登记指纹，防止误覆盖；首次登记可空。 */
    @Pattern(regexp = "^SHA256:[A-Za-z0-9+/]{43}$", message = "当前指纹格式不合法")
    private String expectedCurrentFingerprint;

    @NotBlank(message = "请填写登记或轮换原因")
    @Size(max = 512, message = "操作原因过长")
    private String reason;
}
