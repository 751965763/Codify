package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.CourseTemplateService;
import io.github.kevin.codify.web.dto.req.CourseTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.CourseTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.CourseTemplateDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileDownloadDTO;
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
 * 课程案例模板 REST 控制器（一课一套，仅任课教师与超级管理员可管理）。
 *
 * <p>所有读写都以 courseId 为入口，课程管理权由 Service 层校验；上传与导入均为
 * multipart，文件路径、大小与数量限制在 Service 层统一执行。
 */
@Validated
@RestController
@RequestMapping("/api/v1/course-templates")
@RequiredArgsConstructor
public class CourseTemplateController {

    private final CourseTemplateService courseTemplateService;

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{courseId}")
    public R<CourseTemplateDTO> detail(@PathVariable Long courseId) {
        return R.ok(courseTemplateService.detail(courseId));
    }

    @SaCheckPermission("edu:course-template:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改课程案例模板", menuName = "课程案例模板")
    @PutMapping("/{courseId}")
    public R<Void> update(@PathVariable Long courseId,
                          @Valid @RequestBody CourseTemplateUpdateRequest request) {
        courseTemplateService.update(courseId, request);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除课程案例模板", menuName = "课程案例模板")
    @DeleteMapping("/{courseId}")
    public R<Void> delete(@PathVariable Long courseId) {
        courseTemplateService.delete(courseId);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "上传课程案例模板文件", menuName = "课程案例模板")
    @PostMapping("/{courseId}/files")
    public R<Void> upload(@PathVariable Long courseId,
                          @RequestParam(defaultValue = "false") boolean overwrite,
                          @RequestPart("files") List<MultipartFile> files) {
        courseTemplateService.uploadFiles(courseId, files, overwrite);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "导入课程案例模板压缩包", menuName = "课程案例模板")
    @PostMapping("/{courseId}/archive")
    public R<Void> importArchive(@PathVariable Long courseId,
                                 @RequestParam(defaultValue = "false") boolean overwrite,
                                 @RequestPart("file") MultipartFile file) {
        courseTemplateService.importArchive(courseId, file, overwrite);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{courseId}/files/{fileId}")
    public R<CourseTemplateFileContentDTO> readFile(@PathVariable Long courseId,
                                                    @PathVariable Long fileId) {
        return R.ok(courseTemplateService.readFile(courseId, fileId));
    }

    @SaCheckPermission("edu:course-template:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "保存课程案例模板文件", menuName = "课程案例模板")
    @PutMapping("/{courseId}/files/{fileId}")
    public R<Void> saveFile(@PathVariable Long courseId, @PathVariable Long fileId,
                            @Valid @RequestBody CourseTemplateFileSaveRequest request) {
        courseTemplateService.saveFile(courseId, fileId, request);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除课程案例模板文件", menuName = "课程案例模板")
    @DeleteMapping("/{courseId}/files/{fileId}")
    public R<Void> deleteFile(@PathVariable Long courseId, @PathVariable Long fileId) {
        courseTemplateService.deleteFile(courseId, fileId);
        return R.ok();
    }

    @SaCheckPermission("edu:course-template:list")
    @GetMapping("/{courseId}/files/{fileId}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long courseId, @PathVariable Long fileId) {
        CourseTemplateFileDownloadDTO file = courseTemplateService.downloadFile(courseId, fileId);
        String encoded = URLEncoder.encode(file.getFilename(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.getContent());
    }
}
