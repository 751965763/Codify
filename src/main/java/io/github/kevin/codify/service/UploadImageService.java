package io.github.kevin.codify.service;

import static java.nio.charset.StandardCharsets.US_ASCII;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.config.UploadProperties;
import io.github.kevin.codify.workspace.WorkspacePathUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 图片上传服务：按文件内容签名判定格式，忽略客户端 MIME 的活动性，并使用安全扩展名落盘。
 *
 * <p>SVG/HTML 可执行同源脚本，故只允许无脚本能力的栅格图片。存储目录同时受真实路径校验，
 * 防止预置目录符号链接把上传写到配置根之外。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadImageService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of(".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp");

    private final UploadProperties properties;

    public record UploadResult(String url, String filename) {
    }

    public UploadResult upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件大小不能超过 10MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取上传文件失败");
        }
        if (bytes.length == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件不能为空");
        }
        if (bytes.length > MAX_SIZE) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件大小不能超过 10MB");
        }

        ImageType imageType = detectImageType(bytes);
        String extension = resolveExtension(file.getOriginalFilename(), imageType);
        String filename = UUID.randomUUID().toString().replace("-", "") + extension;
        String month = LocalDate.now().format(MONTH);
        Path root = Path.of(properties.getDir()).toAbsolutePath().normalize();

        try {
            Files.createDirectories(root);
            Path monthDir = WorkspacePathUtils.ensureInside(root, root.resolve(month));
            Files.createDirectories(monthDir);
            Path target = WorkspacePathUtils.ensureInside(monthDir, monthDir.resolve(filename));
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
            String url = "/uploads/" + month + "/" + filename;
            log.info("文件上传成功: {} ({})", url, bytes.length);
            String originalName = file.getOriginalFilename();
            return new UploadResult(url, originalName == null || originalName.isBlank() ? filename : originalName);
        } catch (IOException e) {
            // 只读根文件系统 + 漏挂图片卷时，路径是唯一可自解释的线索
            log.error("文件上传失败 dir={}", root, e);
            throw new BusinessException(ApiCode.INTERNAL,
                    "文件上传失败：存储目录不可写（" + root + "），请联系管理员检查上传挂载卷");
        }
    }

    /** 仅识别允许的栅格格式；SVG/HTML 没有对应签名，天然拒绝。 */
    static ImageType detectImageType(byte[] bytes) {
        if (startsWith(bytes, new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})
                && startsWith(bytes, 12, new byte[] {'I', 'H', 'D', 'R'})) {
            return ImageType.PNG;
        }
        if (startsWith(bytes, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return ImageType.JPEG;
        }
        if (startsWith(bytes, "GIF87a".getBytes(US_ASCII))
                || startsWith(bytes, "GIF89a".getBytes(US_ASCII))) {
            return ImageType.GIF;
        }
        if (startsWith(bytes, "RIFF".getBytes(US_ASCII))
                && startsWith(bytes, 8, "WEBP".getBytes(US_ASCII))
                && (startsWith(bytes, 12, "VP8 ".getBytes(US_ASCII))
                || startsWith(bytes, 12, "VP8L".getBytes(US_ASCII))
                || startsWith(bytes, 12, "VP8X".getBytes(US_ASCII)))) {
            return ImageType.WEBP;
        }
        if (startsWith(bytes, "BM".getBytes(US_ASCII))) {
            return ImageType.BMP;
        }
        throw new BusinessException(ApiCode.VALIDATION_ERROR,
                "文件内容不是受支持的 PNG/JPG/GIF/WebP/BMP 图片");
    }

    private static String resolveExtension(String originalName, ImageType imageType) {
        if (originalName == null || originalName.isBlank()) {
            return imageType.extension;
        }
        String name = originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return imageType.extension;
        }
        String extension = name.substring(dot).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension) || !imageType.extensions.contains(extension)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件扩展名与图片内容不匹配");
        }
        return extension;
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        return startsWith(bytes, 0, signature);
    }

    private static boolean startsWith(byte[] bytes, int offset, byte[] signature) {
        return bytes.length >= offset + signature.length
                && java.util.Arrays.equals(signature,
                java.util.Arrays.copyOfRange(bytes, offset, offset + signature.length));
    }

    private enum ImageType {
        PNG(".png", List.of(".png")),
        JPEG(".jpg", List.of(".jpg", ".jpeg")),
        GIF(".gif", List.of(".gif")),
        WEBP(".webp", List.of(".webp")),
        BMP(".bmp", List.of(".bmp"));

        private final String extension;
        private final List<String> extensions;

        ImageType(String extension, List<String> extensions) {
            this.extension = extension;
            this.extensions = extensions;
        }
    }
}
