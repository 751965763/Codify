package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.workspace.ShareFacadeService;
import io.github.kevin.codify.web.dto.resp.ShareAccessDTO;
import io.github.kevin.codify.web.dto.resp.ShareArchiveDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareFileContentDTO;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 分享只读视图 REST 控制器。 */
@RestController
@RequestMapping("/api/v1/share")
@RequiredArgsConstructor
public class ShareController {

    private final ShareFacadeService shareFacadeService;

    @SaCheckPermission("self:share:access")
    @OperationLog(type = OperTypeEnum.OTHER, value = "访问分享页面", menuName = "求助分享")
    @PostMapping("/{shortCode}/access")
    public R<ShareAccessDTO> access(@PathVariable String shortCode,
                                   @RequestParam(required = false) String password) throws IOException {
        return R.ok(shareFacadeService.access(shortCode, password));
    }

    @SaCheckPermission("self:share:access")
    @GetMapping("/{shortCode}/files")
    public R<ShareFileContentDTO> file(@PathVariable String shortCode,
                                      @RequestParam String path) throws IOException {
        return R.ok(shareFacadeService.file(shortCode, path));
    }

    @SaCheckPermission("self:share:access")
    @GetMapping("/{shortCode}/archive")
    public ResponseEntity<byte[]> archive(@PathVariable String shortCode) throws IOException {
        ShareArchiveDTO archive = shareFacadeService.archive(shortCode);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + archive.filename() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(archive.content());
    }

    @SaCheckPermission("self:share:access")
    @GetMapping("/{shortCode}/comments")
    public R<List<ShareCommentDTO>> comments(@PathVariable String shortCode) throws IOException {
        return R.ok(shareFacadeService.comments(shortCode));
    }
}
