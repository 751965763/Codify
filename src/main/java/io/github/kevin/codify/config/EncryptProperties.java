package io.github.kevin.codify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 加密相关配置属性。
 *
 * <p>绑定前缀 {@code codify.security}，属性 {@code aes-key} 支持通过环境变量
 * {@code CODIFY_SECURITY_AES_KEY} 覆盖（见 application.yml）。
 */
@Component
@ConfigurationProperties(prefix = "codify.security")
public class EncryptProperties {

    /** Base64 编码的 32 字节 AES 密钥，绝不硬编码于业务代码中。 */
    private String aesKey = "";

    /** 可选的存量密文解密密钥；新密文只使用 aesKey。 */
    private String legacyAesKey = "";

    public String getLegacyAesKey() {
        return legacyAesKey;
    }

    public void setLegacyAesKey(String legacyAesKey) {
        this.legacyAesKey = legacyAesKey;
    }

    public String getAesKey() {
        return aesKey;
    }

    public void setAesKey(String aesKey) {
        this.aesKey = aesKey;
    }
}
