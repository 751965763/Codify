package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.SftpFileService;
import io.github.kevin.codify.web.dto.req.FileOperationRequest;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.vo.FileEntryVO;
import io.github.kevin.codify.web.vo.FileListVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * V15 远程文件管理 REST 控制器。
 *
 * <p>每个接口均由 {@link SaCheckPermission} 保护，权限码前缀 {@code exam:file:}；
 * 仅写操作标注 {@link OperationLog}（项目习惯，GET 不记操作日志）。
 */
@Validated
@RestController
@RequestMapping("/api/file-manager")
@RequiredArgsConstructor
public class FileManagerController {

    private final SftpFileService sftpFileService;

    /** 当前登录用户可见且启用的主机列表（不含凭据）。 */
    @SaCheckPermission("exam:file:list")
    @GetMapping("/hosts")
    public R<List<HostDTO>> hosts() {
        return R.ok(sftpFileService.visibleHosts());
    }

    /** 浏览远端目录（内存分页 + 排序）。 */
    @SaCheckPermission("exam:file:list")
    @GetMapping("/list")
    public R<FileListVO> list(
            @RequestParam Long hostId,
            @RequestParam(defaultValue = "/") String path,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortOrder) {
        return R.ok(sftpFileService.list(hostId, path, page, size, sortBy, sortOrder));
    }

    /**
     * 下载：直接写 {@link HttpServletResponse} 绕过返回值处理链。
     *
     * <p>项目 Sa-Token 走 {@code Authorization: Bearer}，前端不能用 {@code <a href>}；
     * {@code void} + {@code HttpServletResponse} 也不受任何全局 {@code ResponseBodyAdvice}
     * 影响，返回的是纯文件流而非 {@link R} 包裹，避免二进制内容被序列化/包壳。
     */
    @SaCheckPermission("exam:file:download")
    @GetMapping("/download")
    public void download(@RequestParam Long hostId,
                         @RequestParam String path,
                         HttpServletResponse response) throws IOException {
        SftpFileService.FileDownload file = sftpFileService.download(hostId, path);
        response.setContentType(file.contentType());
        response.setCharacterEncoding("UTF-8");
        response.setContentLength(file.content().length);
        String encoded = URLEncoder.encode(file.filename(), StandardCharsets.UTF_8).replace("+", "%20");
        // 同时给出 ASCII 回退名，兼容不识别 filename* 的旧客户端
        String fallback = file.filename().replaceAll("[^a-zA-Z0-9._-]", "_");
        response.setHeader("Content-Disposition",
                "attachment; filename=\"" + fallback + "\"; filename*=UTF-8''" + encoded);
        response.getOutputStream().write(file.content());
        response.flushBuffer();
    }

    /** 上传文件（multipart/form-data：file + hostId + path）。 */
    @SaCheckPermission("exam:file:upload")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传文件", menuName = "文件管理")
    @PostMapping("/upload")
    public R<FileEntryVO> upload(@RequestParam("file") MultipartFile file,
                                 @RequestParam Long hostId,
                                 @RequestParam String path) {
        return R.ok(sftpFileService.upload(hostId, path, file));
    }

    /** 新建文件夹。 */
    @SaCheckPermission("exam:file:mkdir")
    @OperationLog(type = OperTypeEnum.ADD, value = "新建文件夹", menuName = "文件管理")
    @PostMapping("/mkdir")
    public R<FileEntryVO> mkdir(@RequestBody @Valid FileOperationRequest request) {
        return R.ok(sftpFileService.mkdir(request.getHostId(), request.getPath(), request.getName()));
    }

    /** 重命名文件 / 目录。 */
    @SaCheckPermission("exam:file:rename")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重命名", menuName = "文件管理")
    @PostMapping("/rename")
    public R<FileEntryVO> rename(@RequestBody @Valid FileOperationRequest request) {
        return R.ok(sftpFileService.rename(request.getHostId(), request.getPath(), request.getName()));
    }

    /** 删除文件 / 目录（isDir 可选，不传时由 Service 用 SFTP stat 自动判断）。 */
    @SaCheckPermission("exam:file:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除文件/目录", menuName = "文件管理")
    @PostMapping("/delete")
    public R<Void> delete(@RequestBody @Valid FileOperationRequest request) {
        sftpFileService.delete(request.getHostId(), request.getPath(),
                Boolean.TRUE.equals(request.getIsDir()));
        return R.ok();
    }
}
