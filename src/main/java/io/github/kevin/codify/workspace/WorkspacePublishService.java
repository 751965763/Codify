package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 项目发布服务：把学生工作区复制到 nginx 可托管的发布目录。
 *
 * <p>发布内容选择规则：
 * <ul>
 *   <li>存在 {@code dist/index.html}（学生自行完成构建）时发布 dist 构建产物；</li>
 *   <li>否则发布工作区源目录（no-build 教学模板可直接运行）。</li>
 * </ul>
 *
 * <p>发布目录与访问地址均按 userId 组织：产物写入发布根目录下的 {@code {userId}/} 子目录，
 * compose 部署由 nginx 把同一卷挂到 {@code /var/www/html/pub} 并以 {@code /publish/{userId}/} 路径对外托管；
 * 本地开发则由 Spring 映射 {@code /publish/**} 到发布目录。
 *
 * <p>安全约束：只复制普通文件与目录，跳过符号链接、隐藏文件/目录、依赖与版本库目录，
 * 目标目录始终限制在发布根目录内，防止路径穿越。
 */
@Service
@RequiredArgsConstructor
public class WorkspacePublishService {

    /** 发布时始终排除的目录（任意层级）。 */
    private static final Set<String> EXCLUDED_DIRS =
            Set.of(".git", "node_modules", ".codify", "__MACOSX");

    private final WorkspaceService workspaceService;
    private final PublishProperties properties;

    /** 发布当前工作区，返回公开访问地址与统计信息。 */
    PublishResult publish(Workspace workspace) {
        Path root = workspaceService.workspaceRoot()
                .resolve(workspace.getNamespace())
                .toAbsolutePath()
                .normalize();
        if (!Files.isDirectory(root)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "工作区目录不存在，请重新进入实验");
        }

        Path dist = root.resolve("dist");
        boolean fromDist = Files.isRegularFile(dist.resolve("index.html"));
        Path source = fromDist ? dist : root;
        if (!Files.isRegularFile(source.resolve("index.html"))) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    fromDist ? "dist/index.html 不存在，无法发布" : "项目缺少 index.html，无法发布");
        }

        Path base = Paths.get(properties.getBaseDir()).toAbsolutePath().normalize();
        String pubKey = String.valueOf(workspace.getUserId());
        Path target = base.resolve(pubKey).normalize();
        if (!target.startsWith(base)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "发布路径非法");
        }

        Path staging = base.resolve(pubKey + ".publishing-" + System.nanoTime());
        try {
            Files.createDirectories(base);
            deleteRecursively(staging);
            Files.createDirectories(staging);
            String contentSecurityPolicy = PreviewCspPolicy.contentSecurityPolicy(
                    workspaceService.cdnAllowlist(workspace.getId()));
            CopyStats stats = copyTree(source, staging, !fromDist, contentSecurityPolicy);
            deleteRecursively(target);
            Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
            return new PublishResult(buildUrl(workspace.getUserId()), LocalDateTime.now(),
                    stats.files, stats.bytes, fromDist ? "dist" : "root");
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "发布失败：" + e.getMessage());
        } finally {
            try {
                deleteRecursively(staging);
            } catch (IOException ignored) {
                // 清理临时目录失败不影响发布结果
            }
        }
    }

    private CopyStats copyTree(Path source, Path target, boolean excludeDist, String contentSecurityPolicy)
            throws IOException {
        CopyStats stats = new CopyStats();
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                    throws IOException {
                Path rel = source.relativize(dir);
                if (!rel.toString().isEmpty() && isExcluded(rel, excludeDist)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                Files.createDirectories(target.resolve(rel.toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    throws IOException {
                Path rel = source.relativize(file);
                if (isExcluded(rel, excludeDist) || attrs.isSymbolicLink()
                        || !attrs.isRegularFile()) {
                    return FileVisitResult.CONTINUE;
                }
                Path dest = target.resolve(rel.toString()).normalize();
                if (!dest.startsWith(target)) {
                    return FileVisitResult.CONTINUE;
                }
                if (isHtml(file)) {
                    injectContentSecurityPolicy(file, dest, contentSecurityPolicy);
                } else {
                    Files.copy(file, dest, StandardCopyOption.REPLACE_EXISTING);
                }
                stats.files++;
                stats.bytes += attrs.size();
                return FileVisitResult.CONTINUE;
            }
        });
        return stats;
    }

    private void injectContentSecurityPolicy(Path source, Path target, String policy) throws IOException {
        if (Files.size(source) > 5 * 1024 * 1024) {
            throw new IOException("发布 HTML 单文件不能超过 5MB");
        }
        String html = Files.readString(source, StandardCharsets.UTF_8);
        String escapedPolicy = policy.replace("&", "&amp;").replace("\"", "&quot;");
        String meta = "<meta http-equiv=\"Content-Security-Policy\" content=\"" + escapedPolicy + "\">";
        String lower = html.toLowerCase(Locale.ROOT);
        int head = lower.indexOf("<head");
        if (head >= 0) {
            int insertAt = lower.indexOf('>', head);
            if (insertAt >= 0) {
                html = html.substring(0, insertAt + 1) + meta + html.substring(insertAt + 1);
            } else {
                html = meta + html;
            }
        } else {
            html = meta + html;
        }
        Files.writeString(target, html, StandardCharsets.UTF_8);
    }

    private boolean isHtml(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".html") || name.endsWith(".htm");
    }

    private boolean isExcluded(Path relative, boolean excludeDist) {
        for (Path segment : relative) {
            String name = segment.toString();
            if (name.startsWith(".")) {
                return true;
            }
            if (EXCLUDED_DIRS.contains(name)) {
                return true;
            }
            if (excludeDist && "dist".equals(name)) {
                return true;
            }
        }
        return false;
    }

    private void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path item : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(item);
            }
        }
    }

    private String buildUrl(Long userId) {
        return properties.getUrlTemplate().replace("{userId}", String.valueOf(userId));
    }

    /** 发布结果。source：dist=构建产物，root=源目录。 */
    public record PublishResult(
            String url,
            LocalDateTime publishedAt,
            int fileCount,
            long sizeBytes,
            String source) {
    }

    private static final class CopyStats {
        private int files;
        private long bytes;
    }
}
