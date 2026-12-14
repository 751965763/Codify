package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.workspace.HelpRequestFacadeService;
import io.github.kevin.codify.workspace.HelpRequestService;
import io.github.kevin.codify.web.dto.resp.HelpCreatedDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestListItemDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkListItemDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 求助单 REST 控制器。 */
@RestController
@RequestMapping("/api/v1/help-requests")
@RequiredArgsConstructor
public class HelpRequestController {

    private final HelpRequestFacadeService helpRequestFacadeService;

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @GetMapping("/collect")
    public R<HelpRequestService.CollectPreview> collect(@RequestParam Long workspaceId) {
        return R.ok(helpRequestFacadeService.collect(workspaceId));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.ADD, value = "发起求助", menuName = "求助分享")
    @PostMapping
    public R<HelpCreatedDTO> create(@Valid @RequestBody CreateRequest request) {
        try {
            return R.ok(helpRequestFacadeService.create(request.getWorkspaceId(), request.getTitle(),
                    request.getDescription(), request.getContextJson(), request.getViewport(),
                    request.getDomDigest(), request.getPageCaptureDataUrl(), request.getMaskedPaths(),
                    request.getExcludedPaths()));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "求助单创建失败：" + e.getMessage());
        }
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @GetMapping
    public R<List<HelpRequestListItemDTO>> list(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) String status) {
        return R.ok(helpRequestFacadeService.list(courseId, status));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改求助状态", menuName = "求助分享",
            beforeState = "@helpRequestFacadeServiceImpl.get(#p0).status",
            afterState = "#result.data.status")
    @PatchMapping("/{id}/status")
    public R<HelpRequestDTO> changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return R.ok(helpRequestFacadeService.changeStatus(id, request.getStatus()));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.ADD, value = "添加求助批注", menuName = "求助分享")
    @PostMapping("/{id}/comments")
    public R<ShareCommentDTO> addComment(@PathVariable Long id, @Valid @RequestBody CommentRequest request) {
        return R.ok(helpRequestFacadeService.addComment(id, request.getFilePath(), request.getLineNo(),
                request.getContent(), request.getParentId()));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @GetMapping("/{id}/comments")
    public R<List<ShareCommentDTO>> comments(@PathVariable Long id) {
        return R.ok(helpRequestFacadeService.comments(id));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @GetMapping("/{id}/share-url")
    public R<ShareLinkListItemDTO> shareUrl(@PathVariable Long id) {
        return R.ok(helpRequestFacadeService.shareUrl(id));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.ADD, value = "签发求助分享链接", menuName = "求助分享")
    @PostMapping("/{id}/share-links")
    public R<ShareLinkListItemDTO> createShareLink(
            @PathVariable Long id, @Valid @RequestBody ShareLinkRequest request) {
        return R.ok(helpRequestFacadeService.createShareLink(id, request.getScope(), request.getPassword(),
                request.getExpiresInHours(), request.getAllowDownload()));
    }

    @SaCheckPermission(value = {"self:help:manage", "edu:course:list"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.DELETE, value = "撤销求助分享链接", menuName = "求助分享")
    @DeleteMapping("/share-links/{linkId}")
    public R<Void> revokeShareLink(@PathVariable Long linkId) {
        helpRequestFacadeService.revokeShareLink(linkId);
        return R.ok();
    }

    @Getter
    @Setter
    public static class CreateRequest {
        private String contextJson;
        private String description;
        private String domDigest;
        private List<String> excludedPaths;
        private String pageCaptureDataUrl;
        private List<String> maskedPaths;
        @NotNull(message = "工作区 ID 不能为空")
        private Long workspaceId;
        @NotBlank(message = "标题不能为空")
        private String title;
        private String viewport;
    }

    @Getter
    @Setter
    public static class StatusRequest {
        @NotBlank(message = "状态不能为空")
        private String status;
    }

    @Getter
    @Setter
    public static class CommentRequest {
        private String filePath;
        private Integer lineNo;
        @NotBlank(message = "批注内容不能为空")
        private String content;
        private Long parentId;
    }

    @Getter
    @Setter
    public static class ShareLinkRequest {
        private Boolean allowDownload;
        private Integer expiresInHours;
        private String password;
        private String scope;
    }
}
