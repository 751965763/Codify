package io.github.kevin.shellforge.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 加密相关配置属性。
 *
 * <p>绑定前缀 {@code shellforge.security}，属性 {@code aes-key} 支持通过环境变量
 * {@code SHELLFORGE_SECURITY_AES_KEY} 覆盖（见 application.yml）。
 */
@Component
@ConfigurationProperties(prefix = "shellforge.security")
public class EncryptProperties {

    /** Base64 编码的 32 字节 AES 密钥，绝不硬编码于业务代码中。 */
    private String aesKey = "";

    public String getAesKey() {
        return aesKey;
    }

    public void setAesKey(String aesKey) {
        this.aesKey = aesKey;
    }
}
