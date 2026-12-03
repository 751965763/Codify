package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.workspace.WorkspaceFacadeService;
import io.github.kevin.codify.workspace.WorkspaceFileService;
import io.github.kevin.codify.workspace.WorkspacePublishService;
import io.github.kevin.codify.web.dto.resp.WorkspaceArchiveDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceIdeDTO;
import io.github.kevin.codify.web.dto.resp.WorkspacePreviewDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 工作区 REST 控制器；归属、路径与归档安全校验由服务层执行。 */
@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
public class WorkspaceController {

    private final WorkspaceFacadeService workspaceFacadeService;

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.ADD, value = "创建或获取工作区", menuName = "Coding工作台")
    @PostMapping
    public R<WorkspaceDTO> create(@Valid @RequestBody CreateRequest request) {
        return R.ok(workspaceFacadeService.create(request.getCourseId()));
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}")
    public R<WorkspaceDTO> info(@PathVariable Long id) {
        return R.ok(workspaceFacadeService.info(id));
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.ADD, value = "应用作业/上机题模板到工作区", menuName = "Coding工作台")
    @PostMapping("/{id}/task-template")
    public R<WorkspaceDTO> applyTaskTemplate(@PathVariable Long id,
                                             @Valid @RequestBody ApplyTaskTemplateRequest request) {
        return R.ok(workspaceFacadeService.applyTaskTemplate(id, request.getOwnerType(), request.getOwnerId()));
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}/tree")
    public R<WorkspaceFileService.TreeNode> tree(@PathVariable Long id) {
        return R.ok(workspaceFacadeService.tree(id));
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}/files")
    public R<WorkspaceFileService.FileContent> read(@PathVariable Long id, @RequestParam String path) {
        return R.ok(workspaceFacadeService.read(id, path));
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "写入工作区文件", menuName = "Coding工作台")
    @PutMapping("/{id}/files")
    public R<WorkspaceFileService.WriteResult> write(@PathVariable Long id, @Valid @RequestBody WriteRequest request) {
        return R.ok(workspaceFacadeService.write(id, request.getPath(), request.getContent(),
                request.isOverwrite(), request.getExpectedUpdatedAt()));
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.ADD, value = "新建工作区目录", menuName = "Coding工作台")
    @PostMapping("/{id}/files/mkdir")
    public R<Void> mkdir(@PathVariable Long id, @Valid @RequestBody PathRequest request) {
        workspaceFacadeService.mkdir(id, request.getPath());
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重命名或移动工作区文件", menuName = "Coding工作台")
    @PostMapping("/{id}/files/rename")
    public R<Void> rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request) {
        workspaceFacadeService.rename(id, request.getFrom(), request.getTo());
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传工作区文件", menuName = "Coding工作台")
    @PostMapping("/{id}/files/upload")
    public R<Void> upload(@PathVariable Long id, @RequestParam String path,
                          @RequestPart("file") MultipartFile file) {
        try {
            workspaceFacadeService.upload(id, path, file.getBytes());
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取上传内容失败");
        }
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除工作区文件", menuName = "Coding工作台")
    @DeleteMapping("/{id}/files")
    public R<Void> delete(@PathVariable Long id, @RequestParam String path) {
        workspaceFacadeService.delete(id, path);
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}/preview")
    public R<WorkspacePreviewDTO> preview(@PathVariable Long id) {
        return R.ok(workspaceFacadeService.preview(id));
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.OTHER, value = "发布项目", menuName = "Coding工作台")
    @PostMapping("/{id}/publish")
    public R<WorkspacePublishService.PublishResult> publish(@PathVariable Long id) {
        return R.ok(workspaceFacadeService.publish(id));
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}/ide")
    public R<WorkspaceIdeDTO> ide(@PathVariable Long id) {
        return R.ok(workspaceFacadeService.ide(id));
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "续期IDE会话", menuName = "Coding工作台")
    @PostMapping("/{id}/ide/heartbeat")
    public R<Void> ideHeartbeat(@PathVariable Long id) {
        workspaceFacadeService.ideHeartbeat(id);
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.OTHER, value = "释放IDE会话", menuName = "Coding工作台")
    @PostMapping("/{id}/ide/release")
    public R<Void> ideRelease(@PathVariable Long id) {
        workspaceFacadeService.ideRelease(id);
        return R.ok();
    }

    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable Long id) throws IOException {
        WorkspaceArchiveDTO archive = workspaceFacadeService.export(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + archive.filename() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(archive.content());
    }

    @SaCheckPermission("edu:workspace:open")
    @OperationLog(type = OperTypeEnum.ADD, value = "导入工作区项目", menuName = "Coding工作台")
    @PostMapping("/{id}/import")
    public R<Integer> importZip(@PathVariable Long id,
                                @RequestParam(defaultValue = "false") boolean overwrite,
                                @RequestPart("file") MultipartFile file) {
        try {
            return R.ok(workspaceFacadeService.importZip(id, overwrite, file.getBytes()));
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "导入失败：" + e.getMessage());
        }
    }

    @Getter
    @Setter
    public static class CreateRequest {
        @NotNull(message = "课程 ID 不能为空")
        private Long courseId;
    }

    @Getter
    @Setter
    public static class ApplyTaskTemplateRequest {
        @NotBlank(message = "模板对象类型不能为空")
        private String ownerType;
        @NotNull(message = "模板对象 ID 不能为空")
        private Long ownerId;
    }

    @Getter
    @Setter
    public static class PathRequest {
        @NotBlank(message = "路径不能为空")
        private String path;
    }

    @Getter
    @Setter
    public static class WriteRequest {
        private String content;
        private boolean dir;
        private boolean overwrite;
        private String expectedUpdatedAt;
        @NotBlank(message = "路径不能为空")
        private String path;
    }

    @Getter
    @Setter
    public static class RenameRequest {
        @NotBlank(message = "源路径不能为空")
        private String from;
        @NotBlank(message = "目标路径不能为空")
        private String to;
    }
}
