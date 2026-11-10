package io.github.kevin.shellforge.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 安全相关 Bean 配置。
 *
 * <p>集中提供 {@link BCryptPasswordEncoder}，供 {@code AuthController}（密码比对）与
 * {@code UserServiceImpl}（密码加密存储）共享同一实例。密码统一使用 BCrypt 哈希，
 * 不与主机凭据的 AES-256-GCM 加密混用。
 */
@Configuration
public class SecurityConfig {

    /** BCrypt 密码编码器（强度默认 10 轮）。 */
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
