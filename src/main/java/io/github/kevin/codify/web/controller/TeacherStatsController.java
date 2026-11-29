package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.TeacherStatsService;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ClassOptionVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.TeacherStatsSummaryVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教师班级视图统计入口。
 *
 * <p>仅暴露参数收集与 {@link R} 包装，数据范围校验与指标计算全部在 Service 完成。
 * 班级维度以 {@code edu_class} 为准，与 {@code organization} 无关。
 */
@RestController
@RequestMapping("/api/v1/teacher/stats")
@RequiredArgsConstructor
public class TeacherStatsController {

    private final TeacherStatsService teacherStatsService;

    /** 一次返回概览/进度/考试/练习四类 P0 指标。 */
    @SaCheckPermission("stats:teacher:view")
    @GetMapping("/summary")
    public R<TeacherStatsSummaryVO> summary(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String range,
            @RequestParam(required = false) Long examId) {
        return R.ok(teacherStatsService.summary(courseId, classId, range, examId));
    }

    /** 班级筛选器数据源。 */
    @SaCheckPermission("stats:teacher:view")
    @GetMapping("/classes")
    public R<List<ClassOptionVO>> classes(@RequestParam(required = false) Long courseId) {
        return R.ok(teacherStatsService.listClasses(courseId));
    }

}
