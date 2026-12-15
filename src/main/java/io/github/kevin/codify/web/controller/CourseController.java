package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.mapper.projection.WorkspaceManageRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.workspace.WorkspaceService;
import io.github.kevin.codify.web.dto.req.ClassCreateRequest;
import io.github.kevin.codify.web.dto.req.ClassUpdateRequest;
import io.github.kevin.codify.web.dto.resp.ClassDTO;
import io.github.kevin.codify.web.dto.req.CourseCreateRequest;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import io.github.kevin.codify.web.dto.req.CourseUpdateRequest;
import io.github.kevin.codify.web.dto.req.CourseOrgsRequest;
import io.github.kevin.codify.web.dto.req.EnrollImportRequest;
import io.github.kevin.codify.web.dto.resp.CourseOrgDTO;
import io.github.kevin.codify.web.dto.resp.EnrollImportResult;
import io.github.kevin.codify.web.dto.resp.EnrollmentDTO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程组织 REST 控制器（SRS 12 章接口设计 · /api/v1 前缀）。
 *
 * <p>GET /courses 按当前用户数据范围返回（学生=选课、教师=任课、超管=全部）；
 * 写操作受 edu:course:* / edu:class:* / edu:enroll:* 权限码保护。
 */
@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;
    private final WorkspaceService workspaceService;

    /** 当前用户可见课程与班级（SRS：GET /api/v1/courses）。 */
    @SaCheckPermission("edu:course:mine")
    @GetMapping
    public R<List<CourseDTO>> listVisible() {
        return R.ok(courseService.listVisibleCourses());
    }

    @SaCheckPermission("edu:course:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增课程", menuName = "课程管理")
    @PostMapping
    public R<CourseDTO> create(@Valid @RequestBody CourseCreateRequest request) {
        return R.ok(courseService.create(request));
    }

    @SaCheckPermission("edu:course:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改课程", menuName = "课程管理",
            beforeState = "@courseServiceImpl.get(#p0).status", afterState = "#result.data.status")
    @PutMapping("/{id}")
    public R<CourseDTO> update(
            @PathVariable Long id, @Valid @RequestBody CourseUpdateRequest request) {
        return R.ok(courseService.update(id, request));
    }

    @SaCheckPermission("edu:course:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除课程", menuName = "课程管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        courseService.delete(id);
        return R.ok();
    }

    @SaCheckPermission("edu:course:list")
    @GetMapping("/{id}/classes")
    public R<List<ClassDTO>> listClasses(@PathVariable Long id) {
        return R.ok(courseService.listClasses(id));
    }

    @SaCheckPermission("edu:class:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增课程班级", menuName = "课程管理")
    @PostMapping("/{id}/classes")
    public R<ClassDTO> addClass(
            @PathVariable Long id, @Valid @RequestBody ClassCreateRequest request) {
        return R.ok(courseService.addClass(id, request));
    }

    @SaCheckPermission("edu:class:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改课程班级", menuName = "课程管理")
    @PutMapping("/{id}/classes/{classId}")
    public R<ClassDTO> updateClass(
            @PathVariable Long id, @PathVariable Long classId,
            @Valid @RequestBody ClassUpdateRequest request) {
        return R.ok(courseService.updateClass(id, classId, request));
    }

    @SaCheckPermission("edu:class:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除课程班级", menuName = "课程管理")
    @DeleteMapping("/{id}/classes/{classId}")
    public R<Void> deleteClass(@PathVariable Long id, @PathVariable Long classId) {
        courseService.deleteClass(id, classId);
        return R.ok();
    }

    @SaCheckPermission("edu:course:list")
    @GetMapping("/{id}/enrollments")
    public R<List<EnrollmentDTO>> listEnrollments(@PathVariable Long id) {
        return R.ok(courseService.listEnrollments(id));
    }

    /** 批量导入选课名单（FR-01-03）。 */
    @SaCheckPermission("edu:enroll:import")
    @OperationLog(type = OperTypeEnum.ADD, value = "批量导入课程选课名单", menuName = "课程管理")
    @PostMapping("/{id}/enrollments/import")
    public R<EnrollImportResult> importEnrollments(
            @PathVariable Long id, @Valid @RequestBody EnrollImportRequest request) {
        return R.ok(courseService.importEnrollments(id, request));
    }

    @SaCheckPermission("edu:enroll:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "移除课程选课记录", menuName = "课程管理")
    @DeleteMapping("/{id}/enrollments/{enrollmentId}")
    public R<Void> removeEnrollment(
            @PathVariable Long id, @PathVariable Long enrollmentId) {
        courseService.removeEnrollment(id, enrollmentId);
        return R.ok();
    }

    /** 课程已关联组织列表（含成员数）。 */
    @SaCheckPermission("edu:course:list")
    @GetMapping("/{id}/orgs")
    public R<List<CourseOrgDTO>> listCourseOrgs(@PathVariable Long id) {
        return R.ok(courseService.listCourseOrgs(id));
    }

    /** 设置课程关联组织，组织内用户自动成为课程学生。 */
    @SaCheckPermission("edu:course:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "设置课程关联组织", menuName = "课程管理")
    @PutMapping("/{id}/orgs")
    public R<Integer> setCourseOrgs(
            @PathVariable Long id, @Valid @RequestBody CourseOrgsRequest request) {
        return R.ok(courseService.setCourseOrgs(id, request));
    }

    // ===================== 课程工作区管理 =====================

    /** 课程下全部学生工作区（含提交计数），供教师查看与清理。 */
    @SaCheckPermission("edu:course:list")
    @GetMapping("/{id}/workspaces")
    public R<List<WorkspaceManageRow>> listWorkspaces(@PathVariable Long id) {
        courseService.assertCourseManageable(id);
        return R.ok(workspaceService.listForManage(id));
    }

    /** 删除单个工作区的运行目录与记录（提交、成绩、附件保留）。 */
    @SaCheckPermission("edu:course:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除课程工作区", menuName = "课程管理")
    @DeleteMapping("/{id}/workspaces/{workspaceId}")
    public R<Void> deleteWorkspace(@PathVariable Long id, @PathVariable Long workspaceId) {
        courseService.assertCourseManageable(id);
        workspaceService.deleteForManage(id, workspaceId);
        return R.ok();
    }

    /** 清空课程下全部工作区（删除课程前的清理入口）。 */
    @SaCheckPermission("edu:course:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "清空课程全部工作区", menuName = "课程管理")
    @DeleteMapping("/{id}/workspaces")
    public R<Integer> clearWorkspaces(@PathVariable Long id) {
        courseService.assertCourseManageable(id);
        return R.ok(workspaceService.clearForManage(id));
    }
}
