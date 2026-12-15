package io.github.kevin.codify.workspace;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public final class PreviewCspPolicy {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> DEFAULT_ORIGINS = List.of(
            "https://cdn.jsdelivr.net", "https://unpkg.com", "https://cdnjs.cloudflare.com");

    private PreviewCspPolicy() {
    }

    public static String normalize(String allowlist) {
        return serialize(entries(allowlist));
    }

    public static Set<String> origins(String allowlist) {
        return entries(allowlist).stream().map(url -> origin(URI.create(url))).collect(
                java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    public static List<String> customScriptUrls(String allowlist) {
        return entries(allowlist).stream()
                .filter(url -> url.endsWith(".js") || url.endsWith(".mjs")).toList();
    }

    private static List<String> entries(String allowlist) {
        if (allowlist == null || allowlist.isBlank()) {
            return new ArrayList<>(DEFAULT_ORIGINS);
        }
        if (allowlist.length() > 2048) {
            throw invalid();
        }
        try {
            JsonNode root = MAPPER.readTree(allowlist);
            if (root == null || !root.isArray() || root.size() > 10) {
                throw invalid();
            }
            List<String> entries = new ArrayList<>();
            for (JsonNode entry : root) {
                if (!entry.isTextual()) {
                    throw invalid();
                }
                URI uri = URI.create(entry.textValue());
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                        || uri.getUserInfo() != null || uri.getQuery() != null
                        || uri.getFragment() != null) {
                    throw invalid();
                }
                String path = uri.getRawPath();
                entries.add(origin(uri) + (path == null || path.isEmpty() || "/".equals(path)
                        ? "" : path));
            }
            return entries;
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static String origin(URI uri) {
        return uri.getScheme().toLowerCase(java.util.Locale.ROOT) + "://"
                + uri.getHost().toLowerCase(java.util.Locale.ROOT)
                + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
    }

    private static Set<String> allowedOrigins(String allowlist) {
        try {
            return origins(allowlist);
        } catch (BusinessException e) {
            return Set.of();
        }
    }

    public static String contentSecurityPolicy(String allowlist) {
        Set<String> origins = allowedOrigins(allowlist);
        String sources = origins.stream().collect(Collectors.joining(" "));
        // script-src 必须带 'unsafe-inline'：课程模板与学生页面普遍使用内联 <script>，
        // 缺少该关键字时浏览器会直接拦截，页面自带的 loading 遮罩永远不会被移除
        // （表现为发布站/预览页"一直转圈"）。脚本仍受 sandbox + connect-src 'none' 约束，
        // 无法调用主站接口。
        return ("default-src 'self'; script-src 'self' 'unsafe-inline' 'unsafe-eval' " + sources
                + "; style-src 'self' 'unsafe-inline' " + sources
                + "; img-src 'self' data: blob: " + sources
                + "; font-src 'self' data: " + sources
                + "; connect-src 'none'; media-src 'self' blob:; object-src 'none';"
                + " base-uri 'none'; form-action 'none';"
                + " sandbox allow-scripts allow-forms allow-modals allow-downloads").trim();
    }

    public static List<String> filterUrls(List<String> urls, String allowlist) {
        Set<String> origins = allowedOrigins(allowlist);
        return urls.stream().filter(url -> {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && origins.contains(origin(uri));
        }).toList();
    }

    private static String serialize(List<String> entries) {
        try {
            return MAPPER.writeValueAsString(entries);
        } catch (JsonProcessingException e) {
            throw invalid();
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ApiCode.VALIDATION_ERROR,
                "CDN 白名单必须为最多 10 个 HTTPS 来源或文件地址的 JSON 数组，不得包含凭据、查询参数或片段");
    }
}
