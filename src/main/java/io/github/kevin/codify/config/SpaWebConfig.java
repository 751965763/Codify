package io.github.kevin.codify.config;

import io.github.kevin.codify.workspace.PublishProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;

/**
 * SPA history 模式回退配置。
 *
 * <p>前端使用 history 路由，任意未命中静态资源的前端路由（如 {@code /dashboard/analytics}）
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

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // V8: 上传文件资源映射（target/upload/ → /uploads/**）
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:target/upload/");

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
