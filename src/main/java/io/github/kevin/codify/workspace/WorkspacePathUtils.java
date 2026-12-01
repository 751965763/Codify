package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;

/**
 * 工作区路径工具：规范化与越界校验（AC-09 / FR-02-04 / FR-02-02）。
 *
 * <p>所有文件 API 的相对路径必须经过 {@link #normalizeAndValidate}：
 * <ul>
 *   <li>拒绝绝对路径、盘符、反斜杠分隔符；</li>
 *   <li>拒绝任何 {@code ..} 段（先 normalize 再前缀校验双保险）；</li>
 *   <li>拒绝空段遗留（{@code //}）与首尾空白；</li>
 *   <li>拒绝指向工作区根之外的词法路径或符号链接真实解析结果。</li>
 * </ul>
 * 命名空间本身仅允许 [a-z0-9-]，杜绝子域/目录两级穿越。
 */
public final class WorkspacePathUtils {

    /** 命名空间字符集：小写字母/数字/连字符（nginx 预览子域正则保持一致）。 */
    private static final Pattern NAMESPACE_PATTERN = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{0,62}[a-z0-9])?$");

    /** 非法文件名：以点开头（隐藏文件）、含非法字符（matches() 全串匹配，故首段带 .*）。 */
    private static final Pattern SEGMENT_ILLEGAL = Pattern.compile("(^\\..*|.*[\\\\:*?\"<>|].*)");

    private WorkspacePathUtils() {
    }

    /**
     * 校验命名空间合法性（c{courseId}-u{userId} 形态）。
     *
     * @throws BusinessException 命名空间为空或含非法字符
     */
    public static String validateNamespace(String namespace) {
        if (namespace == null || namespace.isBlank() || !NAMESPACE_PATTERN.matcher(namespace).matches()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "非法的工作区命名空间");
        }
        return namespace;
    }

    /**
     * 规范化并校验工作区内相对路径。
     *
     * @param rawPath 客户端传入的相对路径（如 index.html、css/style.css）
     * @return 规范化后的相对路径（'/' 分隔，无 ./ 与 ../，非 / 开头）
     * @throws BusinessException 路径越界或非法（调用方须落审计日志，AC-09）
     */
    public static String normalizeAndValidate(String rawPath) {
        if (rawPath == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "路径为空");
        }
        String path = rawPath.trim();
        if (path.isEmpty() || "/".equals(path)) {
            return "";
        }
        if (path.contains("\\") || path.contains("\u0000")) {
            throw new BusinessException(ApiCode.FORBIDDEN, "路径包含非法字符");
        }
        if (path.startsWith("/") || path.contains(":")) {
            throw new BusinessException(ApiCode.FORBIDDEN, "不允许绝对路径");
        }
        // 逐段校验：拒绝 . / .. 段、隐藏文件段、非法字符段
        String[] segments = path.split("/");
        StringBuilder normalized = new StringBuilder();
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                throw new BusinessException(ApiCode.FORBIDDEN, "路径不允许包含上级目录（..）");
            }
            if (SEGMENT_ILLEGAL.matcher(segment).matches()) {
                throw new BusinessException(ApiCode.FORBIDDEN, "文件名非法：" + segment);
            }
            if (normalized.length() > 0) {
                normalized.append('/');
            }
            normalized.append(segment);
        }
        if (normalized.isEmpty()) {
            return "";
        }
        if (normalized.length() > 512) {
            throw new BusinessException(ApiCode.FORBIDDEN, "路径过长");
        }
        return normalized.toString();
    }

    /** 二次校验：词法路径与解析符号链接后的真实路径均须位于 root 之下。 */
    private static final int MAX_SYMLINKS = 64;

    /**
     * 二次校验：解析后的绝对路径必须位于 root 之下（防御 normalize 语义差异）。
     *
     * <p>只做词法 startsWith 会放过目录内指向根外的符号链接。这里逐段解析符号链接，
     * 同时保留尚未创建的尾段，使首次创建工作区/子目录仍可正常通过；不使用简单的
     * NOFOLLOW_LINKS，避免正常目录中的文件访问全部失败。</p>
     *
     * @return 规范化后的绝对路径
     */
    public static Path ensureInside(Path root, Path resolved) {
        if (root == null || resolved == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "路径为空");
        }
        Path absoluteRoot = root.toAbsolutePath();
        Path absoluteResolved = resolved.toAbsolutePath();
        Path normalizedRoot = absoluteRoot.normalize();
        Path normalizedResolved = absoluteResolved.normalize();
        if (!normalizedResolved.startsWith(normalizedRoot)) {
            throw forbidden();
        }
        try {
            Path realRoot = resolveSymbolicLinks(absoluteRoot);
            Path realResolved = resolveSymbolicLinks(absoluteResolved);
            if (!realResolved.startsWith(realRoot)) {
                throw forbidden();
            }
            // 最终组件本身为符号链接时一律拒绝，避免工作区根/文件链接被直接跟随。
            if (Files.isSymbolicLink(absoluteResolved)) {
                throw forbidden();
            }
        } catch (IOException | SecurityException e) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无法安全解析工作区路径");
        }
        return normalizedResolved;
    }

    private static BusinessException forbidden() {
        return new BusinessException(ApiCode.FORBIDDEN, "路径越界：超出工作区根目录");
    }

    /**
     * 不依赖目标存在性逐段解析符号链接；缺失段原样保留，悬空链接也会被解析并参与越界判断。
     */
    private static Path resolveSymbolicLinks(Path path) throws IOException {
        try {
            return path.toRealPath();
        } catch (NoSuchFileException e) {
            // 目标可能尚不存在；下面逐段解析已有父级，并保留缺失尾段。
        }
        Path result = path.getRoot();
        if (result == null) {
            result = path.toAbsolutePath().getRoot();
        }
        Deque<String> pending = new ArrayDeque<>();
        for (Path segment : path) {
            pending.addLast(segment.toString());
        }

        int followed = 0;
        while (!pending.isEmpty()) {
            String segment = pending.removeFirst();
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                Path parent = result.getParent();
                if (parent != null) {
                    result = parent;
                }
                continue;
            }
            Path candidate = result.resolve(segment).normalize();
            BasicFileAttributes attributes;
            try {
                attributes = Files.readAttributes(candidate, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
            } catch (NoSuchFileException e) {
                try {
                    result = result.toRealPath().resolve(segment);
                } catch (NoSuchFileException ignored) {
                    result = result.resolve(segment);
                }
                continue;
            }
            if (!attributes.isSymbolicLink()) {
                result = candidate;
                continue;
            }
            if (++followed > MAX_SYMLINKS) {
                throw new IOException("too many symbolic links");
            }
            Path link = Files.readSymbolicLink(candidate);
            if (link.isAbsolute()) {
                result = link.getRoot();
                if (result == null) {
                    throw new IOException("symbolic link has no root");
                }
            }
            Deque<String> linkSegments = new ArrayDeque<>();
            for (Path linkSegment : link) {
                linkSegments.addFirst(linkSegment.toString());
            }
            while (!linkSegments.isEmpty()) {
                pending.addFirst(linkSegments.removeFirst());
            }
        }
        return result.normalize();
    }
}
