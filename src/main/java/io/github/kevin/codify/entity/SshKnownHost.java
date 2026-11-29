package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 管理员显式登记的 SSH 服务端主机密钥。 */
@Getter
@Setter
@TableName("ssh_known_host")
public class SshKnownHost {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("host")
    private String host;

    @TableField("port")
    private int port;

    @TableField("algorithm")
    private String algorithm;

    /** SSH 公钥 wire format 的 Base64 编码，不是用户登录私钥。 */
    @TableField("key_base64")
    private String keyBase64;

    @TableField("fingerprint")
    private String fingerprint;

    @TableField("registered_at")
    private LocalDateTime registeredAt;

    @TableField("registered_by")
    private Long registeredBy;
}
