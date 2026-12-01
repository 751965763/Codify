package io.github.kevin.codify.config;

import io.github.kevin.codify.workspace.PublishProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;

/**
 * SPA history 模式回退配置。
 *
 * <p>前端使用 history 路由，任意未命中静态资源的前端路由（如 {@code /dashboard/workspace}）
 * 需回退到 {@code index.html}，由前端按路由渲染。本配置用资源处理器实现：
 * 真实存在的静态文件（js/css/图片等）直接返回；其余路径（排除 API/WebSocket/错误页/actuator）
 * 统一返回 {@code index.html}。相比控制器正则映射，此方案对 Spring Boot 4.1 的 PathPattern
 * 解析器零依赖，且天然支持任意层级路由与静态资源共存。
 */
@Configuration
@RequiredArgsConstructor
public class SpaWebConfig implements WebMvcConfigurer {

    private static final String INDEX = "index.html";

    private final PublishProperties publishProperties;
    private final UploadProperties uploadProperties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // V8: 上传文件资源映射；与上传服务共用目录配置
        Path uploadDir = Path.of(uploadProperties.getDir()).toAbsolutePath().normalize();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(resourceLocation(uploadDir));

        // 本地 dev 发布目录映射（compose 部署由 nginx /publish/{userId}/ 托管）
        Path publishDir = Paths.get(publishProperties.getBaseDir())
                .toAbsolutePath()
                .normalize();
        String publishLocation = publishDir.toUri().toString();
        if (!publishLocation.endsWith("/")) {
            publishLocation = publishLocation + "/";
        }
        registry.addResourceHandler("/publish/**")
                .addResourceLocations(publishLocation);

        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(false)
                .addResolver(new SpaFallbackResolver());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UploadResourceSecurityInterceptor())
                .addPathPatterns("/uploads/**");
    }

    private static String resourceLocation(Path directory) {
        String location = directory.toUri().toString();
        return location.endsWith("/") ? location : location + "/";
    }

    /** 上传内容与主站同源，额外使用 CSP sandbox/nosniff 阻断任何文档脚本执行。 */
    static class UploadResourceSecurityInterceptor implements HandlerInterceptor {

        private static final Set<String> INLINE_IMAGE_EXTENSIONS =
                Set.of(".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp");

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            String uri = request.getRequestURI().toLowerCase(Locale.ROOT);
            boolean safeImage = INLINE_IMAGE_EXTENSIONS.stream().anyMatch(uri::endsWith);
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
            response.setHeader("Referrer-Policy", "no-referrer");
            response.setHeader("Content-Disposition", safeImage ? "inline" : "attachment");
            return true;
        }
    }

    static class SpaFallbackResolver extends PathResourceResolver {
        @Override
        protected Resource resolveResourceInternal(HttpServletRequest request,
                                                    String requestPath,
                                                    List<? extends Resource> locations,
                                                    ResourceResolverChain chain) {
            String uri = request.getRequestURI();
            if (isReserved(uri)) {
                // 交给控制器 / 框架处理，绝不回退
                return null;
            }
            // 直接基于 locations 解析真实静态文件（目录不视为命中）
            for (Resource location : locations) {
                try {
                    Resource candidate = location.createRelative(requestPath);
                    if (candidate.exists() && candidate.isReadable()) {
                        // jar 内 classpath 资源 isFile() 为 false，但 URL 以 "/" 结尾的一定是目录。
                        // 文件系统与 jar 内目录 URL 均以 "/" 结尾，因此该判断在两种场景下都有效。
                        if (candidate.getURL().toString().endsWith("/")) {
                            // 命中目录而非文件，不视为静态文件命中，继续尝试回退
                            continue;
                        }
                        return candidate;
                    }
                } catch (IOException ex) {
                    // 解析异常视为未命中，继续尝试回退
                }
            }
            // 未命中静态文件：SPA history 回退
            try {
                return locations.get(0).createRelative(INDEX);
            } catch (IOException ex) {
                return null;
            }
        }

        private boolean isReserved(String uri) {
            return uri.startsWith("/api")
                    || uri.startsWith("/ws")
                    || uri.startsWith("/error")
                    || uri.startsWith("/actuator")
                    || uri.startsWith("/uploads")
                    || uri.startsWith("/publish");
        }
    }
}
