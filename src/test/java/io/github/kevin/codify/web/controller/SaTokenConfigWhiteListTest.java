package io.github.kevin.codify.web.controller;

import io.github.kevin.codify.config.SaTokenConfig;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.config.annotation.InterceptorRegistration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sa-Token 白名单/受保护路径纯单元测试（领域 4：Sa-Token 拦截器，兜底形式）。
 *
 * <p>不启 Spring、不依赖 Sa-Token 运行时。直接构造 {@link SaTokenConfig} 并调用其
 * {@code addInterceptors(InterceptorRegistry)}，再从注册的 {@link InterceptorRegistration}
 * 中读取包含/排除路径模式（通过反射兼容不同 Spring 版本的字段命名），断言：
 * <ul>
 *   <li>受保护路径包含 {@code /api/**}；</li>
 *   <li>白名单精确包含 login / logout / codes / menu / menu.all / error。</li>
 * </ul>
 *
 * <p>作为 {@link SaTokenInterceptorTest} 的兜底：当 {@code @WebMvcTest} 切片下 Sa-Token 拦截器
 * 因环境原因不生效时，本测试仍可稳定验证白名单契约本身。
 */
@DisplayName("SaTokenConfig 白名单与受保护路径（纯单元）")
class SaTokenConfigWhiteListTest {

    @SuppressWarnings("unchecked")
    private List<String> readPatterns(Object registration, String... candidateFields) throws Exception {
        for (String name : candidateFields) {
            try {
                Field f = registration.getClass().getDeclaredField(name);
                f.setAccessible(true);
                Object v = f.get(registration);
                if (v instanceof List) {
                    return new ArrayList<>((List<String>) v);
                }
            } catch (NoSuchFieldException ignored) {
                // 尝试下一个候选字段名
            }
        }
        return List.of();
    }

    /**
     * 反射读取 {@link InterceptorRegistry} 内部已注册的拦截器列表。
     *
     * <p>Spring 7 起 {@code getInterceptors()} 被声明为 protected，非子类无法调用；
     * 直接读取内部字段（候选名 {@code interceptors} / {@code registrations}）以兼容版本差异。
     */
    @SuppressWarnings("unchecked")
    private List<InterceptorRegistration> getInterceptorsViaReflection(InterceptorRegistry registry)
            throws Exception {
        for (String name : new String[]{"interceptors", "registrations"}) {
            try {
                Field f = InterceptorRegistry.class.getDeclaredField(name);
                f.setAccessible(true);
                Object v = f.get(registry);
                if (v instanceof List) {
                    return (List<InterceptorRegistration>) v;
                }
            } catch (NoSuchFieldException ignored) {
                // 尝试下一个候选字段名
            }
        }
        return List.of();
    }

    @Test
    @DisplayName("白名单精确登记认证、预览、IDE 与文档端点，且 /api/** 默认受保护")
    void whiteList_andProtectedPath() throws Exception {
        SaTokenConfig config = new SaTokenConfig();
        InterceptorRegistry registry = new InterceptorRegistry();
        config.addInterceptors(registry);

        // Spring 7 将 InterceptorRegistry.getInterceptors() 设为 protected，
        // 非子类无法直接访问，这里通过反射读取内部注册列表（兼容 registrations/interceptors 两种字段命名）。
        InterceptorRegistration registration = getInterceptorsViaReflection(registry).get(0);
        List<String> includes = readPatterns(registration, "includePatterns", "includePathPatterns");
        List<String> excludes = readPatterns(registration, "excludePatterns", "excludePathPatterns");

        assertThat(includes).contains("/api/**");
        assertThat(excludes).containsExactlyInAnyOrder(
                "/api/auth/login",
                "/api/auth/logout",
                "/api/auth/codes",
                // Sprint 1：v1 认证端点（登录/刷新走 HttpOnly Cookie；注销可无令牌调用以清 Cookie）
                "/api/v1/auth/login",
                "/api/v1/auth/logout",
                "/api/v1/auth/refresh",
                // Sprint 2：冻结预览令牌路由与静态脚本，不放行整个 preview 命名空间
                "/api/v1/preview/collector.js",
                "/api/v1/preview/vendor/vue.js",
                "/api/v1/preview/snapshot/*/*/**",
                "/api/v1/preview/help/*/*/**",
                "/preview/*/**",
                "/preview/__collector.js",
                "/preview/vendor/vue.js",
                // IDE 子域由 nginx auth_request 调用，实际凭证为 HMAC 短期令牌
                "/api/v1/ide/authorize",
                // SpringDoc OpenAPI
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html",
                "/api/menu",
                "/api/menu/all",
                "/error");
    }

    @Test
    @DisplayName("白名单不得放宽为整个 API 或公开资源命名空间")
    void whiteListMustNotUseBroadWildcards() throws Exception {
        InterceptorRegistry registry = new InterceptorRegistry();
        new SaTokenConfig().addInterceptors(registry);
        List<String> excludes = readPatterns(getInterceptorsViaReflection(registry).get(0),
                "excludePatterns", "excludePathPatterns");

        assertThat(excludes).doesNotContain("/api/**", "/api/public/**", "/api/v1/**",
                "/api/v1/preview/**", "/preview/**");
        assertThat(excludes).filteredOn(path -> path.startsWith("/api/v1/ide"))
                .containsExactly("/api/v1/ide/authorize");
    }
}
