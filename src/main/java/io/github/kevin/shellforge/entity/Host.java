package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.github.kevin.shellforge.common.HasAudit;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 主机实体，对应数据库表 {@code host}（MyBatis-Plus 映射）。
 *
 * <p>敏感凭据（密码 / 私钥 / 口令）均以加密后的 {@code *Enc} 字段持久化；
 * 解密后的明文仅作为 {@link TableField#exist() = false} 字段存在于内存，供 SSH 连接使用，绝不落库。
 */
@Getter
@Setter
@TableName("host")
public class Host implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("name")
    private String name;

    @TableField("ip")
    private String ip;

    @TableField("port")
    private int port = 22;

    @TableField("username")
    private String username;

    @TableField("auth_type")
    private AuthType authType;

    @TableField("password_enc")
    private String passwordEnc;

    @TableField("private_key_enc")
    private String privateKeyEnc;

    @TableField("passphrase_enc")
    private String passphraseEnc;

    @TableField("enabled")
    private boolean enabled = true;

    @TableField("group_id")
    private Long groupId;

    @TableField("user_id")
    private Long userId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 解密后的明文密码（不持久化），仅用于 SSH 连接。 */
    @TableField(exist = false)
    private String password;

    /** 解密后的明文私钥（不持久化），仅用于 SSH 连接。 */
    @TableField(exist = false)
    private String privateKey;

    /** 解密后的明文私钥口令（不持久化），仅用于 SSH 连接。 */
    @TableField(exist = false)
    private String passphrase;
}
