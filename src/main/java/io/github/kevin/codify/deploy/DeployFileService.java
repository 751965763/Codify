package io.github.kevin.codify.deploy;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.FileManagerPathUtils;
import io.github.kevin.codify.web.vo.FileEntryVO;
import io.github.kevin.codify.web.vo.FileListVO;
import io.github.kevin.codify.workspace.WorkspacePathUtils;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 部署文件管理：操作挂载进容器的部署目录（{@link DeployFileProperties#getRoot()}）。
 *
 * <p>对外使用以部署根为 {@code /} 的逻辑绝对路径（与原 SFTP 文件页交互一致），
 * 物理落盘前统一经过：
 * <ol>
 *   <li>{@link FileManagerPathUtils#normalize(String)} 拒绝 {@code ..} 穿越与非法字符；</li>
 *   <li>{@link WorkspacePathUtils#ensureInside(Path, Path)} 处理符号链接与真实路径包含校验。</li>
 * </ol>
 * 仅提供浏览、上传、下载、新建文件夹、重命名、删除等基础操作，不提供在线编辑、解压或进程控制。
 */
@Slf4j
@Service
public class DeployFileService {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DeployFileProperties properties;
    private final Path root;

    public DeployFileService(DeployFileProperties properties) {
        this.properties = properties;
        this.root = Path.of(properties.getRoot()).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            log.warn("部署文件根目录不可创建或不可访问: {} ({})", root, e.getMessage());
        }
        log.info("部署文件管理根目录: {}", root);
    }

    /** 部署根的物理路径（供控制器/排障使用）。 */
    public Path getRoot() {
        return root;
    }

    // ===================== 路径映射 =====================

    /** 逻辑绝对路径（{@code /} 为部署根）映射为已校验的物理路径。 */
    public Path resolve(String logicalPath) {
        String norm = FileManagerPathUtils.normalize(logicalPath);
        String relative = "/".equals(norm) ? "" : norm.substring(1);
        Path resolved = root.resolve(relative).normalize();
        return WorkspacePathUtils.ensureInside(root, resolved);
    }

    /** 物理路径反解为逻辑绝对路径。 */
    private String toLogical(Path physical) {
        Path abs = physical.toAbsolutePath().normalize();
        String rel = root.relativize(abs).toString().replace('\\', '/');
        return rel.isEmpty() ? "/" : "/" + rel;
    }

    // ===================== 浏览 =====================

    public FileListVO list(String logicalPath, long page, long size,
                           String sortBy, String sortOrder) {
        Path dir = resolve(logicalPath);
        if (!Files.isDirectory(dir)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "目录不存在或不是目录");
        }

        List<FileEntryVO> all = new ArrayList<>();
        try (Stream<Path> children = Files.list(dir)) {
            children.forEach(p -> all.add(toVO(p)));
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取目录失败：" + e.getMessage());
        }

        boolean asc = !"desc".equalsIgnoreCase(sortOrder);
        Comparator<FileEntryVO> secondary = switch (sortBy == null ? "name" : sortBy) {
            case "size" -> Comparator.comparingLong(FileEntryVO::getSize);
            case "lastModified" -> Comparator.comparing(
                    FileEntryVO::getLastModified,
                    Comparator.nullsLast(String::compareTo));
            case "type" -> Comparator.comparing(FileEntryVO::getType);
            default -> Comparator.comparing(
                    f -> f.getName().toLowerCase(Locale.ROOT));
        };
        if (!asc) {
            secondary = secondary.reversed();
        }
        // 目录始终排在文件之前，且不受升降序影响
        all.sort(Comparator
                .comparing((FileEntryVO f) -> !"DIR".equals(f.getType()))
                .thenComparing(secondary));

        long total = all.size();
        long pageIndex = Math.max(page, 1);
        long pageSize = size <= 0 ? 20 : Math.min(size, 200);
        int from = (int) Math.min((pageIndex - 1) * pageSize, total);
        int to = (int) Math.min(from + pageSize, total);

        FileListVO vo = new FileListVO();
        vo.setRecords(all.subList(from, to));
        vo.setTotal(total);
        vo.setCurrent(pageIndex);
        vo.setSize(pageSize);
        return vo;
    }

    private FileEntryVO toVO(Path p) {
        FileEntryVO vo = new FileEntryVO();
        Path fileName = p.getFileName();
        vo.setName(fileName == null ? "" : fileName.toString());
        vo.setPath(toLogical(p));

        boolean symbolicLink = Files.isSymbolicLink(p);
        boolean directory = Files.isDirectory(p);
        vo.setType(symbolicLink ? "LINK" : directory ? "DIR" : "FILE");

        try {
            BasicFileAttributes attrs =
                    Files.readAttributes(p, BasicFileAttributes.class);
            vo.setSize(attrs.isDirectory() ? 0L : attrs.size());
            if (attrs.lastModifiedTime() != null) {
                vo.setLastModified(TIME_FMT.format(
                        Instant.ofEpochMilli(attrs.lastModifiedTime().toMillis())
                                .atZone(ZoneId.systemDefault())
                                .toLocalDateTime()));
            } else {
                vo.setLastModified("");
            }
        } catch (IOException e) {
            vo.setSize(0L);
            vo.setLastModified("");
        }
        vo.setPermissions(readPermissions(p, directory));
        return vo;
    }

    private String readPermissions(Path p, boolean directory) {
        try {
            Set<PosixFilePermission> perms = Files.getPosixFilePermissions(p);
            return PosixFilePermissions.toString(perms);
        } catch (UnsupportedOperationException | IOException e) {
            return directory ? "drwxr-xr-x" : "-rw-r--r--";
        }
    }

    // ===================== 下载 =====================

    public Path download(String logicalPath) {
        Path file = resolve(logicalPath);
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件不存在或为目录，无法下载");
        }
        try {
            long size = Files.size(file);
            if (size > properties.getMaxDownloadSize()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "文件超过下载上限（" + (properties.getMaxDownloadSize() / 1024 / 1024) + "MB）");
            }
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取文件信息失败：" + e.getMessage());
        }
        return file;
    }

    // ===================== 上传 / 新建 / 重命名 =====================

    public FileEntryVO upload(String parentLogicalPath, String originalFilename,
                             InputStream in, long size) {
        if (size > properties.getMaxUploadSize()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "文件超过上传上限（" + (properties.getMaxUploadSize() / 1024 / 1024) + "MB）");
        }
        String name = FileManagerPathUtils.validateName(originalFilename);
        String parentNorm = FileManagerPathUtils.normalize(parentLogicalPath);
        Path dir = resolve(parentNorm);
        if (!Files.isDirectory(dir)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "上传目录不存在");
        }
        String targetLogical = FileManagerPathUtils.join(parentNorm, name);
        Path target = resolve(targetLogical);
        try {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "上传保存失败：" + e.getMessage());
        }
        log.info("部署文件上传: {}", targetLogical);
        return toVO(target);
    }

    public FileEntryVO mkdir(String parentLogicalPath, String name) {
        String parentNorm = FileManagerPathUtils.normalize(parentLogicalPath);
        String dirName = FileManagerPathUtils.validateName(name);
        String logical = FileManagerPathUtils.join(parentNorm, dirName);
        Path target = resolve(logical);
        if (Files.exists(target)) {
            throw new BusinessException(ApiCode.CONFLICT, "同名文件或目录已存在");
        }
        try {
            Files.createDirectory(target);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "创建文件夹失败：" + e.getMessage());
        }
        log.info("部署目录新建文件夹: {}", logical);
        return toVO(target);
    }

    public FileEntryVO rename(String logicalPath, String newName) {
        String norm = FileManagerPathUtils.normalize(logicalPath);
        if ("/".equals(norm)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "不能重命名部署根目录");
        }
        String targetName = FileManagerPathUtils.validateName(newName);
        int slash = norm.lastIndexOf('/');
        String parentNorm = slash <= 0 ? "/" : norm.substring(0, slash);
        String targetLogical = FileManagerPathUtils.join(parentNorm, targetName);

        Path source = resolve(norm);
        Path target = resolve(targetLogical);
        if (!Files.exists(source)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "待重命名的条目不存在");
        }
        if (Files.exists(target)) {
            throw new BusinessException(ApiCode.CONFLICT, "目标名称已存在");
        }
        try {
            Files.move(source, target);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "重命名失败：" + e.getMessage());
        }
        log.info("部署文件重命名: {} -> {}", norm, targetLogical);
        return toVO(target);
    }

    // ===================== 删除 =====================

    public void delete(String logicalPath) {
        String norm = FileManagerPathUtils.normalize(logicalPath);
        if ("/".equals(norm)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "不能删除部署根目录");
        }
        Path target = resolve(norm);
        if (!Files.exists(target)) {
            return;
        }
        try {
            // 符号链接（即使指向目录）只删除链接本身，不递归删除链接目标
            if (Files.isSymbolicLink(target) || Files.isRegularFile(target)) {
                Files.deleteIfExists(target);
            } else if (Files.isDirectory(target)) {
                deleteRecursively(target);
            } else {
                Files.deleteIfExists(target);
            }
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "删除失败：" + e.getMessage());
        }
        log.warn("部署文件删除: {}", norm);
    }

    private void deleteRecursively(Path dir) throws IOException {
        int maxEntries = properties.getMaxDeleteEntries();
        int maxDepth = properties.getMaxDeleteDepth();
        long baseDepth = dir.getNameCount();

        long count;
        try (Stream<Path> walk = Files.walk(dir)) {
            count = walk.count();
        }
        if (count > maxEntries) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "目录条目数超过删除保护上限（" + maxEntries + "），请分批删除");
        }

        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs)
                    throws IOException {
                if (d.getNameCount() - baseDepth > maxDepth) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "目录深度超过删除保护上限（" + maxDepth + "）");
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException exc)
                    throws IOException {
                Files.deleteIfExists(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
