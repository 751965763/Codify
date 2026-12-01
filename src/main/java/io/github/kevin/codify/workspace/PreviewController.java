package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.web.dto.resp.PreviewFileDTO;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 预览静态服务（FR-02-05 / FR-02-07，本地 dev 直发模式；生产由 nginx 泛域名直发磁盘目录）。
 *
 * <p>职责：
 * <ol>
 *   <li>把工作区目录作为静态站点发布：相对路径资源、SPA 回退 index.html、常见 MIME；</li>
 *   <li>注入严格 CSP 响应头（外部资源仅 CDN 白名单；sandbox 且禁止网络连接），
 *       与 deploy/nginx/nginx.conf 预览 server 块保持同一策略；</li>
 *   <li>对 text/html 响应注入错误采集脚本（先于业务脚本执行，FR-06-03 前置管道）。</li>
 * </ol>
 *
 * <p>隔离依据：本控制器挂载在业务中台端口（dev=8080），主站 dev=5888 —— 不同端口
 * 即不同源；生产模式预览走独立预览子域。容器卷内工作区由 nginx 只读对外，
 * 本控制器是本地开发与兜底通道。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class PreviewController {

    private final WorkspaceService workspaceService;
    private final SnapshotService snapshotService;
    private final HelpRequestFacadeService helpRequestFacadeService;
    private final org.springframework.core.env.Environment environment;

    /** HTML 内注入的采集脚本同源地址（dev 模式）。 */
    private static final String COLLECTOR_SRC = "/preview/__collector.js";

    /** 未关联工作区页面使用的默认预览策略。 */
    private static final String PREVIEW_CSP = PreviewCspPolicy.contentSecurityPolicy(null);

    /**
     * 静态预览入口：/preview/{namespace}/{path...}。
     * namespace 白名单校验 + 路径规范化 + 根前缀校验，与文件 API 同一套工具。
     */
    @GetMapping("/preview/{namespace}/**")
    public ResponseEntity<byte[]> serve(
            @PathVariable String namespace,
            jakarta.servlet.http.HttpServletRequest request) throws IOException {
        io.github.kevin.codify.web.controller.AdminMetricsController.incPreviewRequest();
        String ns = WorkspacePathUtils.validateNamespace(namespace);

        // 解析通配段：/preview/{ns}/xxx/yyy → xxx/yyy
        String wildcard = (String) request.getAttribute(
                org.springframework.web.servlet.HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String best = (String) request.getAttribute(
                org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String remaining = extractRemaining(wildcard, best, ns);

        Path base = workspaceService.workspaceRoot();
        Path root = WorkspacePathUtils.ensureInside(base, base.resolve(ns));
        String normalizedRemaining = remaining.endsWith("/")
                ? remaining.substring(0, remaining.length() - 1) : remaining;
        Path target = WorkspacePathUtils.ensureInside(root,
                normalizedRemaining.isEmpty() ? root : root.resolve(normalizedRemaining));

        // 目录访问 或 未命中：先找该目录自身的 index.html（子目录站点，如
        // static-site/doudou/index.html），找不到再回退工作区根 index.html（SPA，FR-02-05）
        if (Files.isDirectory(target) || !Files.exists(target)) {
            Path index = resolveDirectoryIndex(root, target);
            if (index != null) {
                return serveFile(index, ns, true);
            }
            Path rootIndex = WorkspacePathUtils.ensureInside(root, root.resolve("index.html"));
            if (Files.exists(rootIndex)) {
                return serveFile(rootIndex, ns, true);
            }
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("preview: index.html not found".getBytes(StandardCharsets.UTF_8));
        }
        return serveFile(target, ns, false);
    }

    /**
     * 浏览器错误采集脚本（同源加载，dev 模式直发；nginx 模式由
     * /__codify/collector.js 反代到 /api/v1/preview/collector.js）。
     *
     * <p>注入策略（SRS FR-06-03 / R-08）：先于业务脚本执行、只读上报、不写工作区文件、
     * 采集条数设上限（200 条），避免污染作业或影响页面行为。
     */
    @GetMapping({"/preview/__collector.js", "/api/v1/preview/collector.js"})
    public ResponseEntity<byte[]> collector() {
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("application/javascript"))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).noCache())
                .header("Content-Security-Policy", PREVIEW_CSP)
                .body(CollectorScript.CONTENT.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 内置前端运行时（Vue 3 生产构建，版本与课程 CDN 白名单一致）。
     *
     * <p>为什么需要：教学网络常屏蔽 jsdelivr/unpkg/cdnjs，预览若完全依赖 CDN，
     * 学生页面会永远停在 {@code {{ message }}} 原始模板。工作区加载器优先取本端点，
     * CDN 仅作回退，保证断外网也能预览；nginx 预览域把 /__codify/vendor/vue.js
     * 反代到这里。
     */
    @GetMapping({"/preview/vendor/vue.js", "/api/v1/preview/vendor/vue.js"})
    public ResponseEntity<byte[]> vendorVue() throws IOException {
        ClassPathResource resource = new ClassPathResource("vendor/vue.global.prod.js");
        try (java.io.InputStream in = resource.getInputStream()) {
            return ResponseEntity.ok()
                    .contentType(MediaType.valueOf("application/javascript"))
                    .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                    .header("Content-Security-Policy", PREVIEW_CSP)
                    .body(in.readAllBytes());
        }
    }

    // ===================== 提交版本冻结页面复现（Sprint 4，AC-04） =====================

    private static final long SNAPSHOT_TOKEN_TTL_SECONDS = 3600;
    private static final char[] HMAC_ALPHABET = "HmacSHA256".toCharArray();

    /**
     * 签发快照预览令牌：HMAC-SHA256(snap:{id}:{exp})，1 小时有效。
     * 令牌不可枚举、过期即失效 —— 教师独享的只读复现地址。
     */
    public String signSnapshotToken(long snapshotId) {
        long exp = System.currentTimeMillis() / 1000 + SNAPSHOT_TOKEN_TTL_SECONDS;
        String payload = "snap:" + snapshotId + ":" + exp;
        return snapshotId + "." + exp + "." + hmac(payload);
    }

    /**
     * 签发求助掩码归档预览令牌：HMAC-SHA256(help:{id}:{exp})（Sprint 5，FR-06-11）。
     */
    public String signHelpToken(long helpId) {
        long exp = System.currentTimeMillis() / 1000 + SNAPSHOT_TOKEN_TTL_SECONDS;
        String payload = "help:" + helpId + ":" + exp;
        return helpId + "." + exp + "." + hmac(payload);
    }

    private String hmac(String payload) {
        String secret = environment.getProperty("sa-token.jwt-secret");
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("缺少预览签名密钥 sa-token.jwt-secret");
        }
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance(new String(HMAC_ALPHABET));
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), new String(HMAC_ALPHABET)));
            byte[] sig = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(sig);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 不可用", e);
        }
    }

    private ResponseEntity<byte[]> invalidPreviewToken() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body("preview: invalid token".getBytes(StandardCharsets.UTF_8));
    }

    /** 提交快照的 zip 归档（git commit 导出，供提交归档下载复用）。 */
    public byte[] archiveSnapshotZip(long snapshotId) throws IOException {
        return snapshotService.archiveSnapshotZip(snapshotId);
    }

    /**
     * 冻结页面静态服务：/api/v1/preview/snapshot/{snapshotId}/{token}/**。
     *
     * <p>直接从快照 commit 的 git 树读取（不落盘、不受工作区后续修改影响），
     * 令牌校验失败/过期一律 403。生产环境由 s{snapshotId}.preview.<域名> 反代进入。
     */
    @GetMapping("/api/v1/preview/snapshot/{snapshotId}/{token}/**")
    public ResponseEntity<byte[]> serveSnapshot(
            @PathVariable long snapshotId,
            @PathVariable String token,
            jakarta.servlet.http.HttpServletRequest request) throws IOException {
        io.github.kevin.codify.web.controller.AdminMetricsController.incPreviewRequest();
        // 1) 令牌校验（防枚举：无令牌或过期拒绝）
        String expected;
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3 || Long.parseLong(parts[0]) != snapshotId
                    || Long.parseLong(parts[1]) < System.currentTimeMillis() / 1000) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body("preview: invalid token".getBytes(StandardCharsets.UTF_8));
            }
            expected = hmac("snap:" + parts[0] + ":" + parts[1]);
            if (!java.security.MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body("preview: invalid token".getBytes(StandardCharsets.UTF_8));
            }
        } catch (NumberFormatException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("preview: invalid token".getBytes(StandardCharsets.UTF_8));
        }

        // 2) 从 git 树读取（路径规范化 + 点文件拒绝）
        String wildcard = (String) request.getAttribute(
                org.springframework.web.servlet.HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String relative = extractSnapshotPath(wildcard, token);
        PreviewFileDTO file = snapshotService.readPreviewFile(snapshotId, relative);
        if (file == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body((relative.isEmpty()
                            ? "preview: index.html not found in snapshot"
                            : "preview: file not found in snapshot").getBytes(StandardCharsets.UTF_8));
        }
        return respond(file.content(), file.path(), relative.isEmpty() || !relative.equals(file.path()));
    }

    /**
     * 求助掩码归档冻结页面：/api/v1/preview/help/{helpId}/{token}/**（Sprint 5，FR-06-11）。
     *
     * <p>从求助掩码归档 zip 直读（脱敏后的内容而非学生真实工作区），
     * 令牌校验同快照预览；生产由 h{helpId}.preview.<域名> 反代进入。
     */
    @GetMapping("/api/v1/preview/help/{helpId}/{token}/**")
    public ResponseEntity<byte[]> serveHelp(
            @PathVariable long helpId,
            @PathVariable String token,
            jakarta.servlet.http.HttpServletRequest request) throws IOException {
        io.github.kevin.codify.web.controller.AdminMetricsController.incPreviewRequest();
        // 1) 令牌校验
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3 || Long.parseLong(parts[0]) != helpId
                    || Long.parseLong(parts[1]) < System.currentTimeMillis() / 1000
                    || !java.security.MessageDigest.isEqual(
                            hmac("help:" + parts[0] + ":" + parts[1]).getBytes(StandardCharsets.UTF_8),
                            parts[2].getBytes(StandardCharsets.UTF_8))) {
                return invalidPreviewToken();
            }
        } catch (NumberFormatException e) {
            return invalidPreviewToken();
        }

        // 2) 从掩码归档读取（zip 内路径规范化 + 点文件拒绝）
        String wildcard = (String) request.getAttribute(
                org.springframework.web.servlet.HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String relative = extractHelpPath(wildcard, token);
        PreviewFileDTO file = helpRequestFacadeService.readPreviewFile(helpId, relative);
        if (file == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body((relative.isEmpty()
                            ? "preview: index.html not found in help archive"
                            : "preview: file not found in help archive").getBytes(StandardCharsets.UTF_8));
        }
        return ResponseEntity.ok()
                .contentType(resolveHelpMediaType(file.path()))
                .header("Content-Security-Policy", PREVIEW_CSP)
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", CacheControl.noCache().getHeaderValue())
                .body(file.content());
    }

    private MediaType resolveHelpMediaType(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            return MediaType.TEXT_HTML;
        }
        if (lower.endsWith(".css")) {
            return MediaType.valueOf("text/css");
        }
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) {
            return MediaType.valueOf("application/javascript");
        }
        if (lower.endsWith(".json")) {
            return MediaType.APPLICATION_JSON;
        }
        if (lower.endsWith(".svg")) {
            return MediaType.valueOf("image/svg+xml");
        }
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lower.endsWith(".gif")) {
            return MediaType.IMAGE_GIF;
        }
        if (lower.endsWith(".md") || lower.endsWith(".txt")) {
            return MediaType.valueOf("text/plain");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    private String extractHelpPath(String wildcard, String token) {
        if (wildcard == null) {
            return "";
        }
        String prefix = "/api/v1/preview/help/";
        int tokenEnd = wildcard.indexOf(token) + token.length();
        if (wildcard.startsWith(prefix) && tokenEnd > 0 && tokenEnd <= wildcard.length()) {
            String rest = wildcard.substring(tokenEnd);
            if (rest.startsWith("/")) {
                rest = rest.substring(1);
            }
            return WorkspacePathUtils.normalizeAndValidate(rest);
        }
        return "";
    }

    private ResponseEntity<byte[]> respond(byte[] body, String name, boolean fallbackIndex) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        MediaType mediaType;
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            mediaType = MediaType.TEXT_HTML;
        } else if (lower.endsWith(".css")) {
            mediaType = MediaType.valueOf("text/css");
        } else if (lower.endsWith(".js") || lower.endsWith(".mjs")) {
            mediaType = MediaType.valueOf("application/javascript");
        } else if (lower.endsWith(".json")) {
            mediaType = MediaType.APPLICATION_JSON;
        } else if (lower.endsWith(".svg")) {
            mediaType = MediaType.valueOf("image/svg+xml");
        } else if (lower.endsWith(".png")) {
            mediaType = MediaType.IMAGE_PNG;
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            mediaType = MediaType.IMAGE_JPEG;
        } else if (lower.endsWith(".gif")) {
            mediaType = MediaType.IMAGE_GIF;
        } else {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.set("Content-Security-Policy", PREVIEW_CSP);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        headers.setCacheControl(fallbackIndex
                ? CacheControl.noCache().getHeaderValue()
                : CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic().getHeaderValue());
        return ResponseEntity.ok().headers(headers).body(body);
    }

    private String extractSnapshotPath(String wildcard, String token) {
        if (wildcard == null) {
            return "";
        }
        String prefix = "/api/v1/preview/snapshot/";
        int tokenEnd = wildcard.indexOf(token) + token.length();
        if (wildcard.startsWith(prefix) && tokenEnd > 0 && tokenEnd <= wildcard.length()) {
            String rest = wildcard.substring(tokenEnd);
            if (rest.startsWith("/")) {
                rest = rest.substring(1);
            }
            return WorkspacePathUtils.normalizeAndValidate(rest);
        }
        return "";
    }

    // ===================== 内部 =====================

    /**
     * 目录首页解析：优先目录自身的 index.html / index.htm（子目录站点，
     * 如 {@code static-site/doudou/index.html}）；都没有时返回 null，
     * 由调用方决定是否回退工作区根 index.html（SPA 路由）。
     */
    private Path resolveDirectoryIndex(Path root, Path dir) {
        for (String name : new String[] {"index.html", "index.htm"}) {
            Path candidate = WorkspacePathUtils.ensureInside(root, dir.resolve(name));
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 从通配路径中剥离 /preview/{ns} 前缀，得到工作区内相对路径。
     *
     * <p>注意：剥离后剩余部分形如 {@code /static-site/doudou/}，必须以 '/' 开头，
     * 而 {@link WorkspacePathUtils#normalizeAndValidate} 会把前导 '/' 判为绝对路径并
     * 抛 403 —— 这是此前"子目录里的 index.html 无法预览"的根因，故此处先去掉前导 '/'。
     */
    private String extractRemaining(String wildcard, String pattern, String ns) {
        if (wildcard == null) {
            return "";
        }
        String rest = wildcard;
        String prefix = "/preview/" + ns;
        if (pattern != null && pattern.startsWith("/preview/{namespace}") && wildcard.startsWith(prefix)) {
            rest = wildcard.substring(prefix.length());
        }
        while (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        return WorkspacePathUtils.normalizeAndValidate(rest);
    }

    private ResponseEntity<byte[]> serveFile(Path file, String ns, boolean fallbackIndex)
            throws IOException {
        long size = Files.size(file);
        if (size > 10L * 1024 * 1024) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "预览文件超过 10MB 上限");
        }
        byte[] body = Files.readAllBytes(file);
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        MediaType mediaType = resolveMediaType(name, body);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.set("Content-Security-Policy", PREVIEW_CSP);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Access-Control-Allow-Origin", "*"); // 预览静态资源可被预览域自身读取

        // HTML：注入采集脚本（先于业务脚本：放 head 内最前）
        if (name.endsWith(".html") || name.endsWith(".htm")) {
            headers.set("Content-Security-Policy", workspaceService.previewContentSecurityPolicy(ns));
            String html = new String(body, StandardCharsets.UTF_8);
            html = injectCollector(html);
            body = html.getBytes(StandardCharsets.UTF_8);
            headers.setCacheControl(CacheControl.noCache().getHeaderValue());
        } else {
            headers.setCacheControl(
                    CacheControl.maxAge(Duration.ofHours(1)).cachePublic().getHeaderValue());
        }
        if (fallbackIndex) {
            headers.set(HttpHeaders.CONTENT_LOCATION, "index.html");
        }
        return ResponseEntity.ok().headers(headers).body(body);
    }

    /** 在 </head> 或文档最前注入采集脚本引用（仅静态注入，不改工作区文件）。 */
    private String injectCollector(String html) {
        String snippet = "<script src=\"" + COLLECTOR_SRC
                + "\" data-codify-collector=\"1\"></script>";
        String lower = html.toLowerCase(Locale.ROOT);
        int headEnd = lower.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + snippet + html.substring(headEnd);
        }
        int htmlStart = lower.indexOf("<html");
        if (htmlStart >= 0) {
            int gt = html.indexOf('>', htmlStart);
            if (gt >= 0) {
                return html.substring(0, gt + 1) + snippet + html.substring(gt + 1);
            }
        }
        return snippet + html;
    }

    private MediaType resolveMediaType(String name, byte[] body) {
        if (name.endsWith(".html") || name.endsWith(".htm")) {
            return MediaType.TEXT_HTML;
        }
        if (name.endsWith(".css")) {
            return MediaType.valueOf("text/css");
        }
        if (name.endsWith(".js") || name.endsWith(".mjs")) {
            return MediaType.valueOf("application/javascript");
        }
        if (name.endsWith(".json")) {
            return MediaType.APPLICATION_JSON;
        }
        if (name.endsWith(".svg")) {
            return MediaType.valueOf("image/svg+xml");
        }
        if (name.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (name.endsWith(".gif")) {
            return MediaType.IMAGE_GIF;
        }
        if (name.endsWith(".ico")) {
            return MediaType.valueOf("image/x-icon");
        }
        if (name.endsWith(".md") || name.endsWith(".txt")) {
            return MediaType.valueOf("text/plain");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    /**
     * 采集脚本内容（自研预览注入脚本，SRS 10 章「预览注入脚本」条目）。
     */
    static final class CollectorScript {
        static final String CONTENT = """
                (function () {
                  if (window.__codifyCollectorLoaded) { return; }
                  window.__codifyCollectorLoaded = true;
                  var MAX = 200;
                  var errors = [];

                  function push(entry) {
                    if (errors.length >= MAX) { return; }
                    entry.capturedAt = new Date().toISOString();
                    errors.push(entry);
                    try { console.debug('[codify-collector]', entry.type, entry.message); } catch (e) {}
                  }

                  window.addEventListener('error', function (e) {
                    push({
                      type: 'error',
                      message: e.message || String(e.error || 'script error'),
                      filePath: e.filename || '',
                      lineNumber: e.lineno || null,
                      level: 'error'
                    });
                  });

                  window.addEventListener('unhandledrejection', function (e) {
                    push({
                      type: 'rejection',
                      message: 'Unhandled Promise rejection: ' + String(e.reason),
                      filePath: '',
                      lineNumber: null,
                      level: 'error'
                    });
                  });

                  var origError = console.error.bind(console);
                  console.error = function () {
                    var args = Array.prototype.slice.call(arguments);
                    push({
                      type: 'console',
                      message: args.map(function (a) {
                        try { return typeof a === 'object' ? JSON.stringify(a) : String(a); }
                        catch (err) { return String(a); }
                      }).join(' '),
                      filePath: '',
                      lineNumber: null,
                      level: 'error'
                    });
                    origError.apply(null, args);
                  };

                  // 失败的网络请求（fetch）：只记录状态，不拦截响应
                  var origFetch = window.fetch;
                  if (origFetch) {
                    window.fetch = function () {
                      var url = String(arguments[0] || '');
                      return origFetch.apply(this, arguments).then(function (resp) {
                        if (!resp.ok) {
                          push({
                            type: 'request',
                            message: url + ' -> HTTP ' + resp.status,
                            filePath: '',
                            lineNumber: null,
                            level: 'warn'
                          });
                        }
                        return resp;
                      }, function (err) {
                        push({
                          type: 'request',
                          message: url + ' -> ' + (err && err.message ? err.message : 'network error'),
                          filePath: '',
                          lineNumber: null,
                          level: 'error'
                        });
                        throw err;
                      });
                    };
                  }

                  // Sprint 5 求助单采集入口：window.__codifyGetErrors()
                  window.__codifyGetErrors = function () { return errors.slice(); };
                })();
                """;
    }
}
