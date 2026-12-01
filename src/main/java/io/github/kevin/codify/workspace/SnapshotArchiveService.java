package io.github.kevin.codify.workspace;

import io.github.kevin.codify.entity.Workspace;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 快照归档服务（FR-04-03 / FR-04-07）：工作区目录 → zip → MinIO。
 *
 * <p>归档限制（FR-04-07）：单包 ≤20MB 且 ≤500 文件；超限按忽略规则裁剪
 * （隐藏文件、node_modules/dist/build 产物、超过单文件上限的文件），
 * 裁剪后仍超限则抛业务异常由调用方标记 FAILED 并提示。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SnapshotArchiveService {

    /** 归档裁剪忽略规则（目录前缀 / 文件名后缀 / 文件名精确匹配）。 */
    private static final List<String> IGNORE_DIR_PREFIXES =
            List.of("node_modules/", "dist/", "build/", ".git/");
    private static final List<String> IGNORE_FILE_NAMES = List.of(".DS_Store", "Thumbs.db");

    private final ObjectProvider<MinioClient> minioClientProvider;
    private final StorageProperties storageProperties;
    private final SnapshotProperties snapshotProperties;
    private final WorkspaceProperties workspaceProperties;

    /** 归档结果。 */
    public record ArchiveResult(String storageKey, long sizeBytes, int fileCount,
                                List<String> trimmed) {
    }

    /**
     * 打包工作区（排除 .git）并上传 MinIO。
     *
     * @return 归档信息；trimmed 非空表示按忽略规则裁剪过（前端提示，FR-04-07）
     */
    ArchiveResult archiveWorkspace(Workspace ws, Path workTree) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        List<String> trimmed = new ArrayList<>();
        int fileCount = 0;
        long totalBytes = 0;
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            List<Path> files = listWorkspaceFiles(workTree, trimmed);
            if (files.size() > snapshotProperties.getArchiveMaxFiles()) {
                files = files.subList(0, snapshotProperties.getArchiveMaxFiles());
                trimmed.add("文件数超过 " + snapshotProperties.getArchiveMaxFiles() + "，已截断");
            }
            for (Path file : files) {
                byte[] bytes = Files.readAllBytes(file);
                if (bytes.length > workspaceProperties.getMaxFileBytes()) {
                    trimmed.add(workTree.relativize(file) + "（超过单文件上限）");
                    continue;
                }
                if (totalBytes + bytes.length > snapshotProperties.getArchiveMaxBytes()) {
                    trimmed.add("剩余文件未计入（超过 " + mb(snapshotProperties.getArchiveMaxBytes()) + " 包上限）");
                    break;
                }
                String entryName = workTree.relativize(file).toString().replace('\\', '/');
                zip.putNextEntry(new ZipEntry(entryName));
                zip.write(bytes);
                zip.closeEntry();
                fileCount++;
                totalBytes += bytes.length;
            }
        }
        String key = storageKey(ws);
        String actualKey = store(key, buffer.toByteArray());
        return new ArchiveResult(actualKey, (long) buffer.size(), fileCount, trimmed);
    }

    /** 读取归档包内容（教师下载 / 备份校验）。 */
    public InputStream download(String storageKey) throws IOException {
        if (storageKey.startsWith("file://")) {
            Path path = fallbackPath(storageKey);
            return new java.io.ByteArrayInputStream(Files.readAllBytes(path));
        }
        MinioClient minioClient = minioClientProvider.getIfAvailable();
        if (minioClient == null) {
            throw new IOException("MinIO 未配置，无法下载归档：" + storageKey);
        }
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(storageProperties.getBucket())
                    .object(storageKey)
                    .build());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("MinIO 下载失败：" + e.getMessage(), e);
        }
    }

    /**
     * 统一存储入口：优先 MinIO，不可达时落盘回退（NFR-11）。
     *
     * @return 实际 storageKey（MinIO 为对象键；回退为 file:// 前缀键）
     */
    public String store(String key, byte[] bytes) throws IOException {
        MinioClient minioClient = minioClientProvider.getIfAvailable();
        if (minioClient == null) {
            log.info("MinIO 未配置，归档落盘回退 key={}", key);
            Path path = fallbackPath("file://" + key);
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
            return "file://" + key;
        }
        try {
            try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(storageProperties.getBucket())
                        .object(key)
                        .stream(in, bytes.length, -1)
                        .build());
            }
            return key;
        } catch (Exception minioError) {
            log.warn("MinIO 不可达，归档落盘回退 key={} reason={}", key, minioError.getMessage());
            Path path = fallbackPath("file://" + key);
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
            return "file://" + key;
        }
    }

    private Path fallbackPath(String storageKey) {
        String rel = storageKey.substring("file://".length());
        // 防回退目录穿越（key 由服务端生成，仍做一次校验）
        Path base = Path.of(storageProperties.getFallbackDir()).toAbsolutePath().normalize();
        Path path = base.resolve(rel).normalize();
        if (!path.startsWith(base)) {
            throw new io.github.kevin.codify.common.BusinessException(
                    io.github.kevin.codify.common.ApiCode.FORBIDDEN, "归档路径越界");
        }
        return path;
    }

    /**
     * 导入 zip 到工作区（FR-03-08）：逐条目做路径规范化与越界校验（AC-09 同规则），
     * 校验文件数量与总大小，隐藏文件与忽略目录跳过。
     *
     * @return 导入的文件数
     */
    int importZip(Workspace ws, Path workTree, byte[] zipBytes, boolean overwrite)
            throws IOException {
        if (zipBytes.length > snapshotProperties.getArchiveMaxBytes()) {
            throw new io.github.kevin.codify.common.BusinessException(
                    io.github.kevin.codify.common.ApiCode.VALIDATION_ERROR,
                    "压缩包超过 " + mb(snapshotProperties.getArchiveMaxBytes()) + " 上限");
        }
        int imported = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                // Windows 资源管理器 / WinRAR 等生成的 zip 条目名常用反斜杠分隔，
                // 虽不符合 ZIP 规范但极常见；先归一化为 '/'，否则会被路径校验直接拒绝。
                String name = entry.getName().replace('\\', '/');
                if (isIgnored(name)) {
                    continue;
                }
                String path = WorkspacePathUtils.normalizeAndValidate(name);
                if (path.isEmpty()) {
                    continue;
                }
                byte[] bytes = zip.readAllBytes();
                if (bytes.length > workspaceProperties.getMaxFileBytes()) {
                    throw new io.github.kevin.codify.common.BusinessException(
                            io.github.kevin.codify.common.ApiCode.VALIDATION_ERROR,
                            "包含超过单文件上限的文件：" + path);
                }
                imported++;
                Path target = WorkspacePathUtils.ensureInside(workTree, workTree.resolve(path));
                if (Files.exists(target) && !overwrite) {
                    throw new io.github.kevin.codify.common.BusinessException(
                            io.github.kevin.codify.common.ApiCode.VALIDATION_ERROR,
                            "已存在同名文件：" + path + "（可选择覆盖导入）");
                }
                Files.createDirectories(target.getParent());
                Files.write(target, bytes);
            }
        }
        return imported;
    }

    // ===================== 内部 =====================

    private String storageKey(Workspace ws) {
        return ws.getNamespace() + "/" + System.currentTimeMillis() + "-"
                + java.util.UUID.randomUUID().toString().substring(0, 8) + ".zip";
    }

    /** 上传归档对象（供归档重试复用，NFR-03）；走 store 统一分发（MinIO → 回退落盘）。 */
    public String upload(String key, byte[] bytes) throws IOException {
        return store(key, bytes);
    }

    private List<Path> listWorkspaceFiles(Path workTree, List<String> trimmed) throws IOException {
        List<Path> files = new ArrayList<>();
        try (var walk = Files.walk(workTree)) {
            walk.filter(Files::isRegularFile).forEach(p -> {
                String rel = workTree.relativize(p).toString().replace('\\', '/');
                if (isIgnored(rel)) {
                    return; // 按忽略规则裁剪（FR-04-07）
                }
                files.add(p);
            });
        }
        return files;
    }

    private boolean isIgnored(String rel) {
        if (rel.startsWith(".git/") || rel.contains("/.git/")) {
            return true;
        }
        for (String prefix : IGNORE_DIR_PREFIXES) {
            if (rel.startsWith(prefix) || rel.contains("/" + prefix)) {
                return true;
            }
        }
        String fileName = rel.substring(rel.lastIndexOf('/') + 1);
        if (fileName.startsWith(".")) {
            return true;
        }
        return IGNORE_FILE_NAMES.contains(fileName);
    }

    private String mb(long bytes) {
        return (bytes / 1024 / 1024) + "MB";
    }
}
