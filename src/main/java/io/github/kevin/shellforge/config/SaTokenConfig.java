package io.github.kevin.shellforge.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.shellforge.sa.WildcardStpLogic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 配置：注册登录校验拦截器，保护 {@code /api/**} 下需鉴权的接口。
 *
 * <p>拦截器对每个进入 {@code /api/**} 的请求执行 {@link StpUtil#checkLogin()}，
 * 未登录将抛出 {@code NotLoginException}（由 {@link io.github.kevin.shellforge.common.GlobalExceptionHandler}
 * 统一转换为 401 响应）。登录、权限码、菜单等白名单路径被排除。
 *
 * <p>同时注册自定义 {@link WildcardStpLogic}，使 super-admin 的通配符 "*" 权限码
 * 在 {@code @SaCheckPermission} 校验中生效。
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    /**
     * 注册自定义 StpLogic Bean，替换 Sa-Token 默认实现。
     *
     * <p>通过 {@code @Bean} 注册可确保在 Spring 容器初始化阶段完成替换，
     * 早于任何 AOP 注解处理，使通配符 "*" 在 {@code @SaCheckPermission} 中生效。
     */
    @Bean
    public StpLogic stpLogic() {
        WildcardStpLogic logic = new WildcardStpLogic();
        // 同时通过静态方法注册，兼容 Sa-Token 内部直接使用 StpUtil 静态调用的场景
        StpUtil.setStpLogic(logic);
        return logic;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkLogin()))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/logout",
                        "/api/auth/codes",
                        "/api/menu",
                        "/api/menu/all",
                        "/error");
    }
}
