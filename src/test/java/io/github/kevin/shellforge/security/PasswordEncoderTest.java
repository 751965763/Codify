package io.github.kevin.shellforge.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BCrypt 密码编码器单元测试（领域 1：crypto/BCrypt）。
 *
 * <p>直接 {@code new BCryptPasswordEncoder()} 复刻 {@code SecurityConfig#passwordEncoder()} Bean
 * （同为该构造器，强度默认 10 轮），无需 Spring 上下文。验证：
 * <ul>
 *   <li>对正确明文 {@code matches} 返回 true；</li>
 *   <li>对错误明文 {@code matches} 返回 false；</li>
 *   <li>同一明文两次加密得到不同哈希（随机 salt）。</li>
 * </ul>
 */
@DisplayName("BCryptPasswordEncoder 密码哈希")
class PasswordEncoderTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    @DisplayName("matches 对正确明文返回 true")
    void matches_correctPlaintext_returnsTrue() {
        String hash = encoder.encode("admin123");
        assertThat(encoder.matches("admin123", hash)).isTrue();
    }

    @Test
    @DisplayName("matches 对错误明文（含空串）返回 false")
    void matches_wrongPlaintext_returnsFalse() {
        String hash = encoder.encode("admin123");
        assertThat(encoder.matches("wrong-password", hash)).isFalse();
        assertThat(encoder.matches("", hash)).isFalse();
    }

    @Test
    @DisplayName("同一明文两次加密得到不同哈希（随机 salt），且均可匹配")
    void encode_samePlaintext_differentHash() {
        String h1 = encoder.encode("admin123");
        String h2 = encoder.encode("admin123");
        assertThat(h1).isNotEqualTo(h2);
        assertThat(encoder.matches("admin123", h1)).isTrue();
        assertThat(encoder.matches("admin123", h2)).isTrue();
    }
}
