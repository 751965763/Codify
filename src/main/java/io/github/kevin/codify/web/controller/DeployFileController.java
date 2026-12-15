package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.deploy.DeployFileService;
import io.github.kevin.codify.web.dto.req.FileOperationRequest;
import io.github.kevin.codify.web.vo.FileEntryVO;
import io.github.kevin.codify.web.vo.FileListVO;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 部署文件管理 REST 控制器：操作挂载进容器的本机部署目录（非 SSH/SFTP 远程主机）。
 *
 * <p>复用 {@code exam:file:*} 权限码与 {@link FileOperationRequest} 请求体，
 * 但不使用其中的 {@code hostId} 字段。仅提供浏览、上传、下载、新建文件夹、
 * 重命名、删除等基础文件操作。
 */
@Validated
@RestController
@RequestMapping("/api/deploy-files")
@RequiredArgsConstructor
public class DeployFileController {

    private final DeployFileService deployFileService;

    /** 浏览部署目录（内存分页 + 排序）。 */
    @SaCheckPermission("exam:file:list")
    @GetMapping("/list")
    public R<FileListVO> list(
            @RequestParam(defaultValue = "/") String path,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(200) long size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortOrder) {
        return R.ok(deployFileService.list(path, page, size, sortBy, sortOrder));
    }

    /** 下载部署目录内文件，直接写响应流。 */
    @SaCheckPermission("exam:file:download")
    @GetMapping("/download")
    public void download(@RequestParam String path,
                         HttpServletResponse response) throws IOException {
        Path file = deployFileService.download(path);
        String filename = file.getFileName().toString();
        response.setContentType("application/octet-stream");
        response.setCharacterEncoding("UTF-8");
        response.setContentLengthLong(Files.size(file));
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        String fallback = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        response.setHeader("Content-Disposition",
                "attachment; filename=\"" + fallback + "\"; filename*=UTF-8''" + encoded);
        try (InputStream in = Files.newInputStream(file);
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
        }
        response.flushBuffer();
    }

    /** 上传文件到部署目录（multipart/form-data：file + path）。 */
    @SaCheckPermission("exam:file:upload")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传部署文件", menuName = "部署文件")
    @PostMapping("/upload")
    public R<FileEntryVO> upload(@RequestParam("file") MultipartFile file,
                                 @RequestParam String path) throws IOException {
        return R.ok(deployFileService.upload(
                path, file.getOriginalFilename(), file.getInputStream(), file.getSize()));
    }

    /** 新建文件夹。 */
    @SaCheckPermission("exam:file:mkdir")
    @OperationLog(type = OperTypeEnum.ADD, value = "新建部署文件夹", menuName = "部署文件")
    @PostMapping("/mkdir")
    public R<FileEntryVO> mkdir(@RequestBody @Valid FileOperationRequest request) {
        return R.ok(deployFileService.mkdir(request.getPath(), request.getName()));
    }

    /** 重命名文件 / 目录。 */
    @SaCheckPermission("exam:file:rename")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重命名部署文件", menuName = "部署文件")
    @PostMapping("/rename")
    public R<FileEntryVO> rename(@RequestBody @Valid FileOperationRequest request) {
        return R.ok(deployFileService.rename(request.getPath(), request.getName()));
    }

    /** 删除文件 / 目录（目录递归删除，带条目与深度保护）。 */
    @SaCheckPermission("exam:file:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除部署文件/目录", menuName = "部署文件")
    @PostMapping("/delete")
    public R<Void> delete(@RequestBody @Valid FileOperationRequest request) {
        deployFileService.delete(request.getPath());
        return R.ok();
    }
}
