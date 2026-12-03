package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.service.TaskTemplateService;
import io.github.kevin.codify.web.dto.req.TaskTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.TaskTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.TaskTemplateAvailableDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileDownloadDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateQuestionOptionDTO;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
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

/**
 * 作业 / 上机题代码模板 REST 控制器。
 *
 * <p>所有读写以 {@code ownerType + ownerId} 为入口；权限码复用课程案例模板，
 * 对象管理权（课程管理权 / 题目存在性）由 Service 层校验。
 */
@Validated
@RestController
@RequestMapping("/api/v1/task-templates")
@RequiredArgsConstructor
public class TaskTemplateController {

    private final TaskTemplateService taskTemplateService;
    private final ExamQuestionMapper examQuestionMapper;

    // 学生工作区活动下拉使用：学生只有 edu:workspace:open，没有课程模板管理权限码。
    @SaCheckPermission("edu:workspace:open")
    @GetMapping("/available")
    public R<List<TaskTemplateAvailableDTO>> available(@RequestParam Long courseId) {
        return R.ok(taskTemplateService.available(courseId));
    }

    /**
     * 教师为「上机题」配置模板时的题目下拉选项。
     *
     * <p>直接用课程模板管理权限保护并只返回 id / 名称 / 要求摘要：
     * 教师角色默认没有 exam:question:list，但理应能为题目配置模板；
     * 同时避免把参考答案、客观题选项等敏感字段暴露到模板管理页。
     */
    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/question-options")
    public R<List<TaskTemplateQuestionOptionDTO>> questionOptions() {
        List<ExamQuestion> questions = examQuestionMapper.selectList(
                new QueryWrapper<ExamQuestion>()
                        .select("id", "name", "title")
                        .orderByAsc("id"));
        return R.ok(questions.stream()
                .map(q -> new TaskTemplateQuestionOptionDTO(
                        q.getId(), q.getName(), q.getTitle()))
                .toList());
    }

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{ownerType}/{ownerId}")
    public R<TaskTemplateDTO> detail(@PathVariable String ownerType, @PathVariable Long ownerId) {
        return R.ok(taskTemplateService.detail(ownerType, ownerId));
    }

    @SaCheckPermission("edu:course-template:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改作业/上机题代码模板", menuName = "课程案例模板")
    @PutMapping("/{ownerType}/{ownerId}")
    public R<Void> update(@PathVariable String ownerType, @PathVariable Long ownerId,
                          @Valid @RequestBody TaskTemplateUpdateRequest request) {
        taskTemplateService.update(ownerType, ownerId, request);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除作业/上机题代码模板", menuName = "课程案例模板")
    @DeleteMapping("/{ownerType}/{ownerId}")
    public R<Void> delete(@PathVariable String ownerType, @PathVariable Long ownerId) {
        taskTemplateService.delete(ownerType, ownerId);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传作业/上机题模板文件", menuName = "课程案例模板")
    @PostMapping("/{ownerType}/{ownerId}/files")
    public R<Void> upload(@PathVariable String ownerType, @PathVariable Long ownerId,
                          @RequestParam(defaultValue = "false") boolean overwrite,
                          @RequestPart("files") List<MultipartFile> files) {
        taskTemplateService.uploadFiles(ownerType, ownerId, files, overwrite);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "导入作业/上机题模板压缩包", menuName = "课程案例模板")
    @PostMapping("/{ownerType}/{ownerId}/archive")
    public R<Void> importArchive(@PathVariable String ownerType, @PathVariable Long ownerId,
                                 @RequestParam(defaultValue = "false") boolean overwrite,
                                 @RequestPart("file") MultipartFile file) {
        taskTemplateService.importArchive(ownerType, ownerId, file, overwrite);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{ownerType}/{ownerId}/files/{fileId}")
    public R<TaskTemplateFileContentDTO> readFile(@PathVariable String ownerType, @PathVariable Long ownerId,
                                                  @PathVariable Long fileId) {
        return R.ok(taskTemplateService.readFile(ownerType, ownerId, fileId));
    }

    @SaCheckPermission("edu:course-template:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "保存作业/上机题模板文件", menuName = "课程案例模板")
    @PutMapping("/{ownerType}/{ownerId}/files/{fileId}")
    public R<Void> saveFile(@PathVariable String ownerType, @PathVariable Long ownerId,
                            @PathVariable Long fileId,
                            @Valid @RequestBody TaskTemplateFileSaveRequest request) {
        taskTemplateService.saveFile(ownerType, ownerId, fileId, request);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除作业/上机题模板文件", menuName = "课程案例模板")
    @DeleteMapping("/{ownerType}/{ownerId}/files/{fileId}")
    public R<Void> deleteFile(@PathVariable String ownerType, @PathVariable Long ownerId,
                              @PathVariable Long fileId) {
        taskTemplateService.deleteFile(ownerType, ownerId, fileId);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{ownerType}/{ownerId}/files/{fileId}/download")
    public ResponseEntity<byte[]> download(@PathVariable String ownerType, @PathVariable Long ownerId,
                                           @PathVariable Long fileId) {
        TaskTemplateFileDownloadDTO file = taskTemplateService.downloadFile(ownerType, ownerId, fileId);
        String encoded = URLEncoder.encode(file.getFilename(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.getContent());
    }
}
