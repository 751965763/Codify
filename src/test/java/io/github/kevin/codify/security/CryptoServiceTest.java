package io.github.kevin.codify.security;

import io.github.kevin.codify.config.EncryptProperties;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CryptoService 单元测试：AES-256-GCM 加解密往返、随机 IV、篡改/错误密钥、非法密钥长度。
 *
 * <p>纯单元：直接 {@code new CryptoService(props)} 注入一个自生成的合法 Base64 32 字节密钥，
 * 无需启动 Spring 容器。
 */
@DisplayName("CryptoService AES-256-GCM 加解密")
class CryptoServiceTest {

    /** 全 0 的 32 字节密钥（Base64 编码），作为本测试的“合法”密钥。 */
    private static final String VALID_AES_KEY =
            Base64.getEncoder().encodeToString(new byte[32]);

    private CryptoService cryptoService;

    @BeforeEach
    void setUp() {
        EncryptProperties props = new EncryptProperties();
        props.setAesKey(VALID_AES_KEY);
        cryptoService = new CryptoService(props);
    }

    @Nested
    @DisplayName("加密/解密正确性")
    class RoundTrip {

        @Test
        @DisplayName("加密后解密应得到原文（往返一致）")
        void encryptThenDecrypt_roundTrip() {
            String plain = "my-secret-password-123";
            String cipher = cryptoService.encrypt(plain);
            assertThat(cipher).isNotEqualTo(plain);
            assertThat(cryptoService.decrypt(cipher)).isEqualTo(plain);
        }

        @Test
        @DisplayName("明文含中文/特殊字符也应正确往返")
        void unicode_roundTrip() {
            String plain = "密码@2024#中文测试\n\t";
            assertThat(cryptoService.decrypt(cryptoService.encrypt(plain))).isEqualTo(plain);
        }

        @Test
        @DisplayName("null / 空明文加密与解密均返回 null")
        void nullAndEmpty_handling() {
            assertThat(cryptoService.encrypt(null)).isNull();
            assertThat(cryptoService.decrypt(null)).isNull();
            assertThat(cryptoService.decrypt("")).isNull();
        }
    }

    @Nested
    @DisplayName("随机 IV 与密文不可预测")
    class Randomness {

        @Test
        @DisplayName("相同明文两次加密得到不同密文（随机 12 字节 IV）")
        void samePlaintext_differentCipher() {
            String a = cryptoService.encrypt("hello");
            String b = cryptoService.encrypt("hello");
            String c = cryptoService.encrypt("world");
            assertThat(a).isNotEqualTo(b);
            assertThat(a).isNotEqualTo(c);
        }

        @Test
        @DisplayName("密文结构为 Base64(IV 12 字节 + 密文)，解码后长度大于 12")
        void cipherStructure_hasIvPrefix() {
            String cipher = cryptoService.encrypt("plaintext");
            byte[] decoded = Base64.getDecoder().decode(cipher);
            assertThat(decoded.length).isGreaterThan(12);
        }
    }

    @Nested
    @DisplayName("解密失败（篡改 / 错误密钥）")
    class DecryptFailure {

        @Test
        @DisplayName("密文被篡改后解密应抛异常（GCM tag 校验失败）")
        void tamperedCipher_throws() {
            String cipher = cryptoService.encrypt("secret");
            byte[] bytes = Base64.getDecoder().decode(cipher);
            // 篡改密文区最后 1 字节（位于 IV 之后）
            bytes[bytes.length - 1] ^= 0x01;
            String tampered = Base64.getEncoder().encodeToString(bytes);
            assertThatThrownBy(() -> cryptoService.decrypt(tampered))
                    .isInstanceOf(RuntimeException.class);
        }

        @Test
        @DisplayName("使用另一把 32 字节密钥解密应抛异常")
        void wrongKey_throws() {
            String cipher = cryptoService.encrypt("secret");
            // 构造一把与 VALID_AES_KEY 不同的 32 字节密钥（全 0xAB）
            byte[] otherKey = new byte[32];
            Arrays.fill(otherKey, (byte) 0xAB);
            EncryptProperties wrongProps = new EncryptProperties();
            wrongProps.setAesKey(Base64.getEncoder().encodeToString(otherKey));
            CryptoService wrongService = new CryptoService(wrongProps);

            assertThatThrownBy(() -> wrongService.decrypt(cipher))
                    .isInstanceOf(RuntimeException.class);
        }
    }

    @Nested
    @DisplayName("密钥轮换兼容")
    class KeyRotation {

        private CryptoService serviceWithLegacy(String legacyKey) {
            EncryptProperties props = new EncryptProperties();
            props.setAesKey(VALID_AES_KEY);
            props.setLegacyAesKey(legacyKey);
            return new CryptoService(props);
        }

        @Test
        @DisplayName("当前服务可用旧密钥解密存量密文")
        void legacyCiphertext_remainsReadable() {
            byte[] oldKey = new byte[32];
            Arrays.fill(oldKey, (byte) 0xAB);
            String legacyKey = Base64.getEncoder().encodeToString(oldKey);
            EncryptProperties props = new EncryptProperties();
            props.setAesKey(legacyKey);
            String cipher = new CryptoService(props).encrypt("legacy-password");

            assertThat(serviceWithLegacy(legacyKey).decrypt(cipher)).isEqualTo("legacy-password");
        }

        @Test
        @DisplayName("新密文只使用当前密钥，不能被仅配置旧密钥的服务解密")
        void newCiphertext_usesCurrentKeyOnly() {
            byte[] oldKey = new byte[32];
            Arrays.fill(oldKey, (byte) 0xAB);
            String oldKeyBase64 = Base64.getEncoder().encodeToString(oldKey);
            String cipher = serviceWithLegacy(oldKeyBase64).encrypt("new-password");

            EncryptProperties oldOnlyProps = new EncryptProperties();
            oldOnlyProps.setAesKey(oldKeyBase64);
            assertThatThrownBy(() -> new CryptoService(oldOnlyProps).decrypt(cipher))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("解密失败");
        }

        @Test
        @DisplayName("旧密钥为空时仍只使用当前密钥")
        void blankLegacyKey_isIgnored() {
            assertThat(serviceWithLegacy(" ").decrypt(cryptoService.encrypt("secret"))).isEqualTo("secret");
        }

        @Test
        @DisplayName("非法旧密钥长度必须拒绝启动")
        void illegalLegacyKeyLength_throws() {
            String invalidLegacy = Base64.getEncoder().encodeToString(new byte[16]);
            assertThatThrownBy(() -> serviceWithLegacy(invalidLegacy))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("32 字节");
        }
    }

    @Nested
    @DisplayName("构造期密钥校验")
    class KeyValidation {

        @Test
        @DisplayName("使用非法长度密钥（非 32 字节，此处 16 字节）构造应抛异常")
        void illegalKeyLength_throws() {
            EncryptProperties props = new EncryptProperties();
            props.setAesKey(Base64.getEncoder().encodeToString(new byte[16]));
            assertThatThrownBy(() -> new CryptoService(props))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("使用空密钥（解码为 0 字节）构造应抛异常")
        void emptyKey_throws() {
            EncryptProperties props = new EncryptProperties();
            props.setAesKey("");
            assertThatThrownBy(() -> new CryptoService(props))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
