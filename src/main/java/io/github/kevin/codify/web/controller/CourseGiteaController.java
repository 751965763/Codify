package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.workspace.CourseGiteaSyncService;
import io.github.kevin.codify.web.dto.resp.CourseGiteaBranchDTO;
import io.github.kevin.codify.web.dto.resp.CourseGiteaRepositoryDTO;
import io.github.kevin.codify.web.dto.resp.CourseGiteaSyncResultDTO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程版本库（Gitea）REST 控制器 —— 课程详情「版本库」页签数据源。
 *
 * <p>课程与仓库为推导式 1:1 映射（org=codify-c{id}，repo=course-{id}），
 * 无映射表；教师数据范围由 {@link CourseService#assertCourseManageable} 保证
 * （仅任课教师或 super-admin）。
 */
@RestController
@RequestMapping("/api/v1/courses/{courseId}/gitea")
@RequiredArgsConstructor
public class CourseGiteaController {

    private final CourseGiteaSyncService courseGiteaSyncService;
    private final CourseService courseService;

    /** 课程仓库信息（组织/仓库/地址/分支数）。 */
    @SaCheckPermission("edu:course:list")
    @GetMapping("/repository")
    public R<CourseGiteaRepositoryDTO> repository(@PathVariable Long courseId) {
        courseService.assertCourseManageable(courseId);
        return R.ok(courseGiteaSyncService.repository(courseId));
    }

    /** 课程下全部学生分支。 */
    @SaCheckPermission("edu:course:list")
    @GetMapping("/branches")
    public R<List<CourseGiteaBranchDTO>> branches(@PathVariable Long courseId) throws Exception {
        courseService.assertCourseManageable(courseId);
        return R.ok(courseGiteaSyncService.branches(courseId));
    }

    /** 手动同步：幂等推送课程下全部学生工作区到各自分支。 */
    @SaCheckPermission("edu:course:edit")
    @OperationLog(type = OperTypeEnum.OTHER, value = "课程仓库同步", menuName = "课程管理")
    @PostMapping("/sync")
    public R<CourseGiteaSyncResultDTO> sync(@PathVariable Long courseId) throws Exception {
        courseService.assertCourseManageable(courseId);
        return R.ok(courseGiteaSyncService.syncCourse(courseId));
    }
}
