package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传控制器（V8 新增）。
 *
 * <p>图片粘贴上传支持：接收 multipart 文件，存储到
 * {@code target/upload/yyyyMM/uuid.ext}，返回可访问的 URL。
 */
@Slf4j
@RestController
@RequestMapping("/api/upload")
public class UploadController {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyyMM");

    /** 上传根目录，默认为项目 target/upload */
    @Value("${codify.upload.dir:#{systemProperties['user.dir']}/target/upload}")
    private String uploadDir;

    /** 允许的图片 MIME 类型 */
    private static final java.util.Set<String> ALLOWED_IMAGE_TYPES = java.util.Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp", "image/bmp", "image/svg+xml");

    /** 最大文件大小：10MB */
    private static final long MAX_SIZE = 10 * 1024 * 1024;

    @SaCheckPermission("self:image:upload")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传图片", menuName = "文件管理")
    @PostMapping
    public R<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return R.fail(400, "文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            return R.fail(400, "文件大小不能超过 10MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_TYPES.contains(contentType)) {
            return R.fail(400, "仅支持 PNG/JPG/GIF/WebP/BMP/SVG 图片格式");
        }

        try {
            String month = LocalDate.now().format(MONTH_FMT);
            String originalName = file.getOriginalFilename();
            String ext = "";
            if (originalName != null && originalName.lastIndexOf('.') > 0) {
                ext = originalName.substring(originalName.lastIndexOf('.')).toLowerCase();
            }
            if (ext.isEmpty()) {
                // 从 MIME 类型推断扩展名
                ext = inferExtension(contentType);
            }
            String filename = UUID.randomUUID().toString().replace("-", "") + ext;

            Path monthDir = Paths.get(uploadDir, month);
            Files.createDirectories(monthDir);
            Path targetPath = monthDir.resolve(filename);
            file.transferTo(targetPath.toFile());

            String url = "/uploads/" + month + "/" + filename;
            log.info("文件上传成功: {} ({})", url, file.getSize());

            return R.ok(Map.of("url", url, "filename", originalName != null ? originalName : filename));
        } catch (IOException e) {
            log.error("文件上传失败", e);
            return R.fail(500, "文件上传失败: " + e.getMessage());
        }
    }

    private String inferExtension(String mimeType) {
        return switch (mimeType) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            case "image/bmp" -> ".bmp";
            case "image/svg+xml" -> ".svg";
            default -> ".png";
        };
    }
}
