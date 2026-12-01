package io.github.kevin.codify.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URL;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 纯 JUnit5 + Mockito 测试，用于验证 {@link SpaWebConfig.SpaFallbackResolver} 的修复：
 * 当资源位于 jar 内 classpath（{@code isFile()} 为 {@code false}，但 URL 不以 {@code "/"} 结尾）时，
 * 应返回真实静态文件而非 {@code index.html}。
 *
 * <p>注意：刻意不使用 {@code @WebMvcTest}/{@code @MockBean}/{@code @MockitoBean}，以兼容 Spring Boot 4.1 的测试注解变更。
 */
@ExtendWith(MockitoExtension.class)
class SpaWebConfigTest {

    private static final String INDEX = "index.html";

    @Mock
    private HttpServletRequest request;

    @Mock
    private Resource location;

    /** 模拟 jar 内 classpath 资源：isFile() 为 false，但 getURL() 不以 "/" 结尾。 */
    @Mock
    private Resource jarJsCandidate;

    @Mock
    private Resource dirCandidate;

    @Mock
    private Resource indexCandidate;

    /**
     * 真实存在的 jar 内静态文件应直接返回该文件（而非 index.html）。
     * 这正是修复前会失败的场景：旧逻辑用 {@code isFile()} 判断，jar 内资源返回 false 被误判为未命中。
     */
    @Test
    void resolveJarResourceReturnsRealFileNotIndex() throws Exception {
        SpaWebConfig.SpaFallbackResolver resolver = new SpaWebConfig.SpaFallbackResolver();

        String requestPath = "jse/index-index-BToSyRAp.js";
        when(request.getRequestURI()).thenReturn("/jse/index-index-BToSyRAp.js");
        when(location.createRelative(requestPath)).thenReturn(jarJsCandidate);
        when(jarJsCandidate.exists()).thenReturn(true);
        when(jarJsCandidate.isReadable()).thenReturn(true);
        when(jarJsCandidate.getURL())
                .thenReturn(new URL("jar:file:/app.jar!/BOOT-INF/classes/static/jse/index-index-BToSyRAp.js"));

        Resource result = resolver.resolveResourceInternal(request, requestPath, List.of(location), null);

        assertNotNull(result, "jar 内真实静态文件不应被回退到 index.html");
        assertSame(jarJsCandidate, result);
    }

    /**
     * 命中目录（URL 以 "/" 结尾）时不视为静态文件命中，应继续回退到 index.html。
     * 防止把目录资源当文件返回。
     */
    @Test
    void resolveDirectoryFallsBackToIndex() throws Exception {
        SpaWebConfig.SpaFallbackResolver resolver = new SpaWebConfig.SpaFallbackResolver();

        String requestPath = "js/";
        when(request.getRequestURI()).thenReturn("/js/");
        when(location.createRelative(requestPath)).thenReturn(dirCandidate);
        when(dirCandidate.exists()).thenReturn(true);
        when(dirCandidate.isReadable()).thenReturn(true);
        when(dirCandidate.getURL())
                .thenReturn(new URL("jar:file:/app.jar!/BOOT-INF/classes/static/js/"));
        when(location.createRelative(INDEX)).thenReturn(indexCandidate);

        Resource result = resolver.resolveResourceInternal(request, requestPath, List.of(location), null);

        assertNotNull(result, "目录资源应回退到 index.html");
        assertSame(indexCandidate, result);
    }

    /**
     * 保留路径保护：/api 等预留路径必须返回 null，绝不回退。
     */
    @Test
    void reservedApiPathReturnsNull() throws Exception {
        SpaWebConfig.SpaFallbackResolver resolver = new SpaWebConfig.SpaFallbackResolver();

        when(request.getRequestURI()).thenReturn("/api/users");

        Resource result = resolver.resolveResourceInternal(request, "api/users", List.of(location), null);

        assertNull(result, "/api 路径应交给控制器处理，绝不回退");
    }

    @Test
    void uploadImagesReceiveIsolationHeadersAndInlineDisposition() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/uploads/202611/photo.png");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean proceed = new SpaWebConfig.UploadResourceSecurityInterceptor()
                .preHandle(request, response, new Object());

        org.junit.jupiter.api.Assertions.assertTrue(proceed);
        org.junit.jupiter.api.Assertions.assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
        org.junit.jupiter.api.Assertions.assertEquals("default-src 'none'; sandbox",
                response.getHeader("Content-Security-Policy"));
        org.junit.jupiter.api.Assertions.assertEquals("inline", response.getHeader("Content-Disposition"));
    }

    @Test
    void unexpectedUploadDocumentIsForcedToDownload() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/uploads/202611/payload.html");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new SpaWebConfig.UploadResourceSecurityInterceptor().preHandle(request, response, new Object());

        org.junit.jupiter.api.Assertions.assertEquals("attachment", response.getHeader("Content-Disposition"));
        org.junit.jupiter.api.Assertions.assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
        org.junit.jupiter.api.Assertions.assertEquals("default-src 'none'; sandbox",
                response.getHeader("Content-Security-Policy"));
    }
}
