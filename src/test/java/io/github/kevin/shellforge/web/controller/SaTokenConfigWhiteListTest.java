package io.github.kevin.shellforge.web.controller;

import io.github.kevin.shellforge.config.SaTokenConfig;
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
    @DisplayName("白名单包含 login/logout/codes/menu/menu.all/error，且 /api/** 受保护")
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
                "/api/menu",
                "/api/menu/all",
                "/error");
    }
}
