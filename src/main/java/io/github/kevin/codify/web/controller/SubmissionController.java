package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.workspace.GroupGradeService;
import io.github.kevin.codify.workspace.SubmissionAttachmentService;
import io.github.kevin.codify.workspace.SubmissionFacadeService;
import io.github.kevin.codify.workspace.SubmissionGiteaService;
import io.github.kevin.codify.workspace.SubmissionService;
import io.github.kevin.codify.workspace.SubmissionSyncService;
import io.github.kevin.codify.web.dto.req.GroupGradeRequest;
import io.github.kevin.codify.web.dto.resp.GiteaBranchesDTO;
import io.github.kevin.codify.web.dto.resp.GiteaCommitsDTO;
import io.github.kevin.codify.web.dto.resp.GiteaFileDTO;
import io.github.kevin.codify.web.dto.resp.GiteaTreeDTO;
import io.github.kevin.codify.web.dto.resp.GroupGradeDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionArchiveDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionAttachmentCountDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionAttachmentDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionPreviewDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 作业提交 REST 控制器。 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SubmissionController {

    private final SubmissionService submissionService;
    private final SubmissionAttachmentService attachmentService;
    private final SubmissionFacadeService submissionFacadeService;
    private final SubmissionGiteaService submissionGiteaService;
    private final SubmissionSyncService submissionSyncService;
    private final GroupGradeService groupGradeService;

    @SaCheckPermission("edu:submission:create")
    @OperationLog(type = OperTypeEnum.ADD, value = "提交作业", menuName = "课程管理")
    @PostMapping("/submissions")
    public R<SubmissionService.SubmitResult> submit(@Valid @RequestBody SubmitRequest request) {
        try {
            return R.ok(submissionService.submit(StpUtil.getLoginIdAsLong(),
                    request.getAssignmentId(), request.getLateReason(),
                    request.getAttachmentIds()));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "提交失败：" + e.getMessage());
        }
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/submissions")
    public R<List<SubmissionService.SubmissionRow>> list(@PathVariable Long assignmentId) {
        return R.ok(submissionService.listForAssignment(assignmentId));
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/gitea/branches")
    public R<GiteaBranchesDTO> giteaBranches(@PathVariable Long assignmentId) {
        return R.ok(submissionGiteaService.branches(assignmentId));
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/gitea/commits")
    public R<GiteaCommitsDTO> giteaCommits(
            @PathVariable Long assignmentId, @RequestParam String branch) {
        return R.ok(submissionGiteaService.commits(assignmentId, branch));
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/gitea/tree")
    public R<GiteaTreeDTO> giteaTree(
            @PathVariable Long assignmentId, @RequestParam String branch,
            @RequestParam(required = false) String commitId) {
        return R.ok(submissionGiteaService.tree(assignmentId, branch, commitId));
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/gitea/file")
    public R<GiteaFileDTO> giteaFile(
            @PathVariable Long assignmentId,
            @RequestParam String branch,
            @RequestParam String path,
            @RequestParam(required = false) String commitId) {
        return R.ok(submissionGiteaService.file(assignmentId, branch, path, commitId));
    }

    @SaCheckPermission("edu:submission:create")
    @GetMapping("/assignments/{assignmentId}/my-submissions")
    public R<List<SubmissionService.SubmissionRow>> mySubmissions(@PathVariable Long assignmentId) {
        return R.ok(submissionService.listMineForAssignment(assignmentId));
    }

    @SaCheckPermission(value = {"edu:submission:list", "edu:submission:create"}, mode = SaMode.OR)
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重试作业代码同步", menuName = "作业管理",
            afterState = "#result.data.syncStatus")
    @PostMapping("/submissions/{id}/sync-retry")
    public R<SubmissionService.SubmissionRow> retrySync(@PathVariable Long id) {
        return R.ok(submissionSyncService.retry(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckPermission(value = {"edu:submission:list", "edu:submission:create"}, mode = SaMode.OR)
    @GetMapping("/submissions/{id}")
    public R<SubmissionService.SubmissionRow> detail(@PathVariable Long id) {
        return R.ok(submissionFacadeService.detail(id));
    }

    @SaCheckPermission(value = {"edu:submission:list", "edu:submission:create"}, mode = SaMode.OR)
    @GetMapping("/submissions/{id}/preview")
    public R<SubmissionPreviewDTO> preview(@PathVariable Long id) {
        return R.ok(submissionFacadeService.preview(id));
    }

    @SaCheckPermission(value = {"edu:submission:download", "edu:submission:create"}, mode = SaMode.OR)
    @GetMapping("/submissions/{id}/archive")
    public ResponseEntity<byte[]> archive(@PathVariable Long id) throws IOException {
        SubmissionArchiveDTO archive = submissionFacadeService.archive(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + archive.filename() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(archive.content());
    }

    @SaCheckPermission("edu:submission:download")
    @OperationLog(type = OperTypeEnum.EXPORT, value = "导出整作业提交", menuName = "作业管理")
    @GetMapping("/assignments/{assignmentId}/archive")
    public ResponseEntity<byte[]> exportAssignment(@PathVariable Long assignmentId) throws IOException {
        SubmissionArchiveDTO archive = submissionFacadeService.exportAssignment(assignmentId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + archive.filename() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(archive.content());
    }

    @SaCheckPermission("edu:submission:grade")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "登记作业成绩", menuName = "作业管理")
    @PutMapping("/submissions/{id}/grade")
    public R<SubmissionService.SubmissionRow> grade(
            @PathVariable Long id, @Valid @RequestBody GradeRequest request) {
        return R.ok(submissionService.gradeRow(
                id, request.getScore(), request.getComment(), StpUtil.getLoginIdAsLong()));
    }

    // ===== 小组评分（G3）：组内已提交成员同分，个人评分可覆盖 =====

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/group-grades")
    public R<List<GroupGradeDTO>> groupGrades(@PathVariable Long assignmentId) {
        return R.ok(groupGradeService.list(assignmentId));
    }

    @SaCheckPermission("edu:submission:grade:group")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "小组评分", menuName = "作业管理",
            afterState = "#result.data.score")
    @PutMapping("/assignments/{assignmentId}/groups/{groupId}/grade")
    public R<GroupGradeDTO> gradeGroup(@PathVariable Long assignmentId,
                                       @PathVariable Long groupId,
                                       @Valid @RequestBody GroupGradeRequest request) {
        return R.ok(groupGradeService.save(assignmentId, groupId, request.getScore(),
                request.getComment(), StpUtil.getLoginIdAsLong()));
    }

    // ===== 作业附件（V1.3）：代码提交的可选说明文档 =====

    @SaCheckPermission("edu:submission:create")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传作业附件", menuName = "作业管理",
            afterState = "#result.data.fileName")
    @PostMapping(value = "/submissions/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<SubmissionAttachmentDTO> uploadAttachment(
            @RequestParam("assignmentId") Long assignmentId,
            @RequestParam("file") MultipartFile file) {
        return R.ok(attachmentService.upload(StpUtil.getLoginIdAsLong(), assignmentId, file));
    }

    @SaCheckPermission("edu:submission:create")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除作业附件", menuName = "作业管理")
    @DeleteMapping("/submissions/attachments/{id}")
    public R<Void> deleteAttachment(@PathVariable Long id) {
        attachmentService.deleteTemp(StpUtil.getLoginIdAsLong(), id);
        return R.ok(null);
    }

    @SaCheckPermission(value = {"edu:submission:list", "edu:submission:create"}, mode = SaMode.OR)
    @GetMapping("/submissions/{id}/attachments")
    public R<List<SubmissionAttachmentDTO>> attachments(@PathVariable Long id) {
        return R.ok(attachmentService.listBySubmission(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckPermission(value = {"edu:submission:list", "edu:submission:create"}, mode = SaMode.OR)
    @GetMapping("/submissions/attachments/{id}/file")
    public ResponseEntity<byte[]> attachmentFile(@PathVariable Long id) {
        SubmissionAttachmentService.AttachmentFile file =
                attachmentService.load(id, StpUtil.getLoginIdAsLong());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, inlineDisposition(file.fileName()))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }

    @SaCheckPermission("edu:submission:list")
    @GetMapping("/assignments/{assignmentId}/attachment-counts")
    public R<List<SubmissionAttachmentCountDTO>> attachmentCounts(@PathVariable Long assignmentId) {
        return R.ok(attachmentService.countByAssignment(assignmentId));
    }

    /** RFC 5987 文件名：保留 ASCII 兜底名，非 ASCII 走 filename*，避免头注入。 */
    private static String inlineDisposition(String fileName) {
        String safe = fileName == null ? "attachment" : fileName;
        String ascii = safe.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        String encoded = java.net.URLEncoder.encode(safe, java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
        return "inline; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    @Getter
    @Setter
    public static class SubmitRequest {
        @NotNull(message = "作业 ID 不能为空")
        private Long assignmentId;
        private String lateReason;
        /** V1.3：随本次提交绑定的附件（可选，最多 3 份）。 */
        @Size(max = 3, message = "一次提交最多附 3 个文件")
        private List<Long> attachmentIds;
    }

    @Getter
    @Setter
    public static class GradeRequest {
        private String comment;
        private Integer score;
    }
}
