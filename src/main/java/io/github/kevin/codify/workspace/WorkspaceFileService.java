package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.service.SysOperationLogService;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 虚拟文件服务（FR-02-04 / AC-09）：工作区文件树的增删改查。
 *
 * <p>安全铁律：
 * <ol>
 *   <li>任何路径先经 {@link WorkspacePathUtils#normalizeAndValidate}，再
 *       {@link WorkspacePathUtils#ensureInside} 二次前缀校验；</li>
 *   <li>越界/非法路径一律 403 并写审计日志（AC-09：拒绝并留痕）；</li>
 *   <li>隐藏文件（. 开头）不可见、不可写（nginx 预览域同步拦截）。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceFileService {

    private static final ReentrantLock[] WRITE_LOCKS = java.util.stream.IntStream.range(0, 64)
            .mapToObj(index -> new ReentrantLock()).toArray(ReentrantLock[]::new);

    private final WorkspaceService workspaceService;
    private final WorkspaceProperties properties;
    private final SysOperationLogService operationLogService;

    /** 文件树节点。 */
    public record TreeNode(List<TreeNode> children, boolean dir, String path, long size) {
    }

    /** 文件内容。 */
    public record FileContent(String content, String path, LocalDateTime updatedAt) {
    }

    public record WriteResult(String path, LocalDateTime updatedAt) {
    }

    // ===================== 树 =====================

    TreeNode tree(Workspace ws) {
        Path root = resolveRoot(ws);
        return buildNode(root, root, true);
    }

    private TreeNode buildNode(Path root, Path current, boolean dir) {
        String relative = root.relativize(current).toString().replace('\\', '/');
        if (!dir) {
            try {
                return new TreeNode(null, false, relative, Files.size(current));
            } catch (IOException e) {
                return new TreeNode(null, false, relative, 0);
            }
        }
        List<TreeNode> children = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(current)) {
            for (Path child : stream) {
                String name = child.getFileName().toString();
                if (name.startsWith(".") || Files.isSymbolicLink(child)) {
                    continue; // 隐藏文件与符号链接不出树，避免递归跟随到工作区外
                }
                children.add(buildNode(root, child, Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)));
            }
        } catch (IOException e) {
            log.warn("读取目录失败 {}: {}", current, e.getMessage());
        }
        children.sort(Comparator
                .comparing((TreeNode n) -> !n.dir())
                .thenComparing(TreeNode::path));
        return new TreeNode(children, true, relative, 0);
    }

    // ===================== 读 =====================

    FileContent read(Workspace ws, String rawPath) {
        Path target = resolveSecure(ws, rawPath);
        if (!Files.exists(target) || Files.isDirectory(target)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "文件不存在：" + rawPath);
        }
        try {
            long size = Files.size(target);
            if (size > properties.getMaxFileBytes()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "文件超过 " + (properties.getMaxFileBytes() / 1024 / 1024) + "MB 上限，禁止读取");
            }
            return new FileContent(Files.readString(target, StandardCharsets.UTF_8),
                    WorkspacePathUtils.normalizeAndValidate(rawPath),
                    Files.getLastModifiedTime(target).toInstant()
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取文件失败：" + e.getMessage());
        }
    }

    // ===================== 教师回看（练习未提交时兜底读当前工作区） =====================

    /**
     * 按工作区 ID 读当前文件树（只读，不做归属校验）。
     *
     * <p>供练习记录回看在「尚未提交快照」时兜底展示当前代码；访问权限由调用方
     * （练习记录的数据范围校验）负责，本方法不做归属校验。
     */
    public TreeNode treeOfWorkspace(Long workspaceId) {
        return tree(workspaceService.getWorkspaceById(workspaceId));
    }

    /** 按工作区 ID 读单个文件内容（只读，权限同上）。 */
    public FileContent readOfWorkspace(Long workspaceId, String rawPath) {
        return read(workspaceService.getWorkspaceById(workspaceId), rawPath);
    }

    // ===================== 写（编辑器自动保存/新建） =====================

    WriteResult write(Workspace ws, String rawPath, String content, boolean overwrite,
                      String expectedUpdatedAt, Long actorUserId) {
        String path = WorkspacePathUtils.normalizeAndValidate(rawPath);
        if (path.isEmpty()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "不能写工作区根目录");
        }
        Path target = resolveSecure(ws, path);
        Path root = resolveRoot(ws);
        ReentrantLock lock = WRITE_LOCKS[Math.floorMod(ws.getId().hashCode(), WRITE_LOCKS.length)];
        lock.lock();
        Path temporary = null;
        try {
            boolean exists = Files.exists(target);
            if (exists && !overwrite) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件已存在：" + path);
            }
            LocalDateTime expected = parseExpectedVersion(expectedUpdatedAt);
            if (expected != null && (!exists || !expected.equals(lastModified(target)))) {
                throw new BusinessException(ApiCode.CONFLICT, "文件已被其他页面修改，请重新加载后再保存");
            }
            byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
            if (bytes.length > properties.getMaxFileBytes()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "文件超过 " + (properties.getMaxFileBytes() / 1024 / 1024) + "MB 上限");
            }
            long delta = bytes.length - (exists ? Files.size(target) : 0);
            ensureQuota(ws, root, delta);
            Files.createDirectories(target.getParent());
            temporary = target.resolveSibling("." + target.getFileName() + "." + UUID.randomUUID() + ".tmp");
            Files.write(temporary, bytes, StandardOpenOption.CREATE_NEW);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                throw new BusinessException(ApiCode.INTERNAL, "当前文件系统不支持原子写入");
            }
            temporary = null;
            refreshSize(ws, root);
            return new WriteResult(path, lastModified(target));
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "写入文件失败：" + e.getMessage());
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    log.warn("清理工作区临时文件失败：{}", temporary);
                }
            }
            lock.unlock();
        }
    }

    private LocalDateTime parseExpectedVersion(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件版本格式无效");
        }
    }

    private LocalDateTime lastModified(Path target) throws IOException {
        return Files.getLastModifiedTime(target).toInstant()
                .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    // ===================== 目录 =====================

    void mkdir(Workspace ws, String rawPath) {
        String path = WorkspacePathUtils.normalizeAndValidate(rawPath);
        if (path.isEmpty()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "目录名不能为空");
        }
        Path target = resolveSecure(ws, path);
        try {
            Files.createDirectories(target);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "创建目录失败：" + e.getMessage());
        }
    }

    // ===================== 删除 / 重命名 =====================

    void delete(Workspace ws, String rawPath) {
        String path = WorkspacePathUtils.normalizeAndValidate(rawPath);
        if (path.isEmpty()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "不能删除工作区根目录");
        }
        Path target = resolveSecure(ws, path);
        Path root = resolveRoot(ws);
        if (!Files.exists(target)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "路径不存在：" + path);
        }
        try (Stream<Path> walk = Files.walk(target)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException | UncheckedIOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "删除失败：" + e.getMessage());
        }
        refreshSize(ws, root);
    }

    void rename(Workspace ws, String rawFrom, String rawTo) {
        String from = WorkspacePathUtils.normalizeAndValidate(rawFrom);
        String to = WorkspacePathUtils.normalizeAndValidate(rawTo);
        if (from.isEmpty() || to.isEmpty()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "重命名路径不能为空");
        }
        Path source = resolveSecure(ws, from);
        Path target = resolveSecure(ws, to);
        if (!Files.exists(source)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "源路径不存在：" + from);
        }
        if (Files.exists(target)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "目标已存在：" + to);
        }
        try {
            Files.createDirectories(target.getParent());
            Files.move(source, target);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "重命名失败：" + e.getMessage());
        }
    }

    // ===================== 上传（multipart 由 Controller 解析后传入） =====================

    void upload(Workspace ws, String rawPath, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "上传内容为空");
        }
        if (bytes.length > properties.getMaxFileBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "超过单文件 " + (properties.getMaxFileBytes() / 1024 / 1024) + "MB 上限");
        }
        String path = WorkspacePathUtils.normalizeAndValidate(rawPath);
        if (path.isEmpty()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "上传路径不能为空");
        }
        Path target = resolveSecure(ws, path);
        Path root = resolveRoot(ws);
        try {
            ensureQuota(ws, root, bytes.length);
            Files.createDirectories(target.getParent());
            Files.write(target, bytes, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            refreshSize(ws, root);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "上传失败：" + e.getMessage());
        }
    }

    // ===================== 内部 =====================

    private Path resolveRoot(Workspace ws) {
        String namespace = WorkspacePathUtils.validateNamespace(ws.getNamespace());
        Path base = workspaceService.workspaceRoot();
        return WorkspacePathUtils.ensureInside(base, base.resolve(namespace));
    }

    private Path resolveSecure(Workspace ws, String rawPath) {
        try {
            String path = WorkspacePathUtils.normalizeAndValidate(rawPath);
            Path root = resolveRoot(ws);
            return WorkspacePathUtils.ensureInside(root,
                    path.isEmpty() ? root : root.resolve(path));
        } catch (BusinessException e) {
            // AC-09：路径越界尝试写审计日志（拒绝并留痕）
            auditPathViolation(ws, rawPath, e.getMessage());
            throw e;
        }
    }

    private void auditPathViolation(Workspace ws, String rawPath, String reason) {
        try {
            SysOperationLogDTO opLog = new SysOperationLogDTO();
            opLog.setOperUser("workspace:" + ws.getNamespace());
            opLog.setOperPath(rawPath == null ? "" : rawPath);
            opLog.setOperType("SECURITY");
            opLog.setOperTime(LocalDateTime.now());
            opLog.setRequestMethod("PATH");
            opLog.setResponseStatus(403);
            opLog.setOperParam(reason);
            opLog.setDurationMs(0);
            // 基线表的 created_at 无 DEFAULT，须显式赋值
            opLog.setCreatedAt(LocalDateTime.now());
            operationLogService.saveAsync(opLog);
            log.warn("[AC-09] 路径越界已拦截并留痕 workspace={} path={} reason={}",
                    ws.getNamespace(), rawPath, reason);
        } catch (Exception e) {
            log.error("写审计日志失败", e);
        }
    }

    private void ensureQuota(Workspace ws, Path root, long incomingDelta) {
        long current = dirSize(root);
        if (current + incomingDelta > properties.getQuotaBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "超出工作区配额（" + (properties.getQuotaBytes() / 1024 / 1024) + "MB），请清理文件");
        }
    }

    private void refreshSize(Workspace ws, Path root) {
        ws.setSizeBytes(dirSize(root));
    }

    private long dirSize(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .mapToLong(p -> {
                        try {
                            return Files.size(p);
                        } catch (IOException e) {
                            return 0;
                        }
                    })
                    .sum();
        } catch (IOException e) {
            return 0;
        }
    }
}
