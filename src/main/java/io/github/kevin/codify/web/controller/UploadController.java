package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.UploadImageService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传控制器（V8 新增）。
 *
 * <p>图片粘贴上传支持：接收 multipart 文件，由服务按内容签名校验后存储到
 * {@code target/upload/yyyyMM/uuid.ext}，返回可访问的 URL。</p>
 */
@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
public class UploadController {

    private final UploadImageService uploadImageService;

    @SaCheckPermission("self:image:upload")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传图片", menuName = "文件管理")
    @PostMapping
    public R<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        UploadImageService.UploadResult result = uploadImageService.upload(file);
        return R.ok(Map.of("url", result.url(), "filename", result.filename()));
    }
}
