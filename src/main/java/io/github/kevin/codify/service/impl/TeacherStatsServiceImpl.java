package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.mapper.TeacherStatsMapper;
import io.github.kevin.codify.mapper.projection.TeacherStatsPO;
import io.github.kevin.codify.service.TeacherStatsService;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ChapterRateVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ClassOptionVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ExamVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.OverviewVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.PracticeVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ProgressVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.ScoreBucketVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.TeacherStatsSummaryVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.TrendPointVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 教师班级视图统计实现。
 *
 * <p>口径：班级取 {@code edu_class}；正式考试按学生 × 考试会话聚合，
 * 总分取 {@code exam_session.total_score}，与上机练习记录分开统计。
 * 教师只能查看 {@code edu_teacher_course} 中任课的课程，越权直接抛业务异常（fail-close）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeacherStatsServiceImpl implements TeacherStatsService {

    /** 及格线：实体中未入库，P0 按默认常量并随响应返回给前端明示。 */
    private static final int PASS_LINE = 60;

    private final TeacherStatsMapper teacherStatsMapper;

    @Override
    @Transactional(readOnly = true)
    public TeacherStatsSummaryVO summary(Long courseId, Long classId, String range, Long examId) {
        long teacherId = currentTeacherId();
        Long effectiveCourseId = resolveCourseId(teacherId, courseId);
        validateScope(teacherId, effectiveCourseId, classId);

        TeacherStatsPO.ContextRow context = teacherStatsMapper.context(effectiveCourseId, classId);
        LocalDateTime start = resolveStart(range);

        TeacherStatsPO.OverviewRow overviewRow =
                teacherStatsMapper.overview(teacherId, effectiveCourseId, classId, start);
        long studentCount = nvl(overviewRow == null ? null : overviewRow.getStudentCount());
        long activeCount = nvl(overviewRow == null ? null : overviewRow.getActiveCount());

        List<TeacherStatsPO.ChapterRow> chapterRows =
                teacherStatsMapper.chapterCompletion(effectiveCourseId, classId);
        List<ChapterRateVO> chapters = chapterRows.stream()
                .map(row -> new ChapterRateVO(
                        row.getChapterId(),
                        row.getChapterName(),
                        rate(nvl(row.getDoneCount()), studentCount)))
                .toList();
        double chapterCompletionRate = chapters.stream()
                .mapToDouble(ChapterRateVO::completionRate)
                .average()
                .orElse(0.0);

        TeacherStatsPO.ExamAggRow examRow = teacherStatsMapper.examAggregate(
                effectiveCourseId, classId, examId, start, PASS_LINE);
        long attendanceCount = examRow == null ? 0L : nvl(examRow.getAttendanceCount());
        long scoredCount = examRow == null ? 0L : nvl(examRow.getScoredCount());
        long passCount = examRow == null ? 0L : nvl(examRow.getPassCount());
        List<ScoreBucketVO> distribution = teacherStatsMapper
                .scoreDistribution(effectiveCourseId, classId, examId, start)
                .stream()
                .map(row -> new ScoreBucketVO(row.getLabel(), nvl(row.getCount())))
                .toList();

        TeacherStatsPO.PracticeRow practiceRow =
                teacherStatsMapper.practice(effectiveCourseId, classId, start);
        long submissionCount = practiceRow == null ? 0L : nvl(practiceRow.getSubmissionCount());
        long lateCount = practiceRow == null ? 0L : nvl(practiceRow.getLateCount());
        List<TrendPointVO> trend = buildTrend(range,
                teacherStatsMapper.submissionTrend(effectiveCourseId, classId, start));

        return new TeacherStatsSummaryVO(
                effectiveCourseId,
                context == null ? null : context.getCourseName(),
                classId,
                context == null ? null : context.getClassName(),
                range,
                PASS_LINE,
                new OverviewVO(studentCount, activeCount),
                new ProgressVO(chapterCompletionRate, chapters),
                new ExamVO(
                        rate(attendanceCount, studentCount),
                        rate(passCount, scoredCount),
                        round(examRow == null ? null : examRow.getAvgScore()),
                        round(examRow == null ? null : examRow.getMaxScore()),
                        round(examRow == null ? null : examRow.getMinScore()),
                        scoredCount,
                        distribution),
                new PracticeVO(submissionCount, rate(submissionCount, studentCount), lateCount),
                trend);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClassOptionVO> listClasses(Long courseId) {
        long teacherId = currentTeacherId();
        Long effectiveCourseId = resolveCourseId(teacherId, courseId);
        validateScope(teacherId, effectiveCourseId, null);
        return teacherStatsMapper.listClasses(teacherId, effectiveCourseId).stream()
                .map(row -> new ClassOptionVO(row.getId(), row.getName()))
                .toList();
    }

    /** 登录态 fail-close：取不到登录 id 直接抛未授权，禁止 null 静默放行。 */
    private long currentTeacherId() {
        try {
            return StpUtil.getLoginIdAsLong();
        } catch (Exception e) {
            log.warn("教师统计接口未登录访问被拒绝");
            throw new BusinessException(ApiCode.UNAUTHORIZED, "请先登录");
        }
    }

    private Long resolveCourseId(long teacherId, Long courseId) {
        if (courseId != null) {
            return courseId;
        }
        Long first = StpUtil.hasRole("super-admin")
                ? teacherStatsMapper.firstCourseId()
                : teacherStatsMapper.firstTeachingCourseId(teacherId);
        if (first == null) {
            throw new BusinessException(ApiCode.FORBIDDEN,
                    StpUtil.hasRole("super-admin") ? "暂无可统计课程" : "您尚未任教任何课程");
        }
        return first;
    }

    /** 数据范围校验：教师限任课课程，管理员限平台已有课程；班级必须属于该课程。 */
    private void validateScope(long teacherId, Long courseId, Long classId) {
        boolean allowed = StpUtil.hasRole("super-admin")
                ? teacherStatsMapper.countCourse(courseId) > 0
                : teacherStatsMapper.countTeachingCourse(teacherId, courseId) > 0;
        if (!allowed) {
            log.warn("越权访问课程统计 userId={}, courseId={}", teacherId, courseId);
            throw new BusinessException(ApiCode.FORBIDDEN, "无权查看该课程的统计数据");
        }
        if (classId != null && teacherStatsMapper.countClassInCourse(courseId, classId) == 0L) {
            log.warn("越权访问班级统计 teacherId={}, courseId={}, classId={}", teacherId, courseId, classId);
            throw new BusinessException(ApiCode.FORBIDDEN, "该班级不属于所选课程");
        }
    }

    /** 7d/30d 按天补零；本学期/全部时间按自然月合并（提交次数与迟交次数可直接相加）。 */
    private List<TrendPointVO> buildTrend(String range, List<TeacherStatsPO.TrendRow> rows) {
        List<TeacherStatsPO.TrendRow> safeRows = rows == null ? List.of() : rows;
        if ("7d".equals(range) || "30d".equals(range)) {
            Map<String, TeacherStatsPO.TrendRow> byDate = new LinkedHashMap<>();
            for (TeacherStatsPO.TrendRow row : safeRows) {
                byDate.put(row.getDate(), row);
            }
            int days = "7d".equals(range) ? 7 : 30;
            LocalDate today = LocalDate.now();
            List<TrendPointVO> points = new ArrayList<>(days);
            for (int i = days - 1; i >= 0; i--) {
                LocalDate day = today.minusDays(i);
                TeacherStatsPO.TrendRow row = byDate.get(day.toString());
                points.add(new TrendPointVO(day.toString(),
                        row == null ? 0L : nvl(row.getSubmissions()),
                        row == null ? 0L : nvl(row.getLateCount())));
            }
            return points;
        }
        Map<String, long[]> monthly = new LinkedHashMap<>();
        for (TeacherStatsPO.TrendRow row : safeRows) {
            String key = row.getDate().substring(0, 7);
            long[] acc = monthly.computeIfAbsent(key, ignored -> new long[2]);
            acc[0] += nvl(row.getSubmissions());
            acc[1] += nvl(row.getLateCount());
        }
        List<TrendPointVO> points = new ArrayList<>(monthly.size());
        monthly.forEach((key, acc) -> points.add(new TrendPointVO(key, acc[0], acc[1])));
        return points;
    }

    /** 7d/30d 为近 N 天；term 为本学期开学日；其余（含空）表示不限时间。 */
    private LocalDateTime resolveStart(String range) {
        if (range == null || range.isBlank()) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        return switch (range) {
            case "7d" -> now.minusDays(7);
            case "30d" -> now.minusDays(30);
            case "term" -> termStart(now);
            default -> null;
        };
    }

    private LocalDateTime termStart(LocalDateTime now) {
        int year = now.getYear();
        int month = now.getMonthValue();
        if (month >= 9) {
            return LocalDate.of(year, 9, 1).atStartOfDay();
        }
        return LocalDate.of(year - 1, 9, 1).atStartOfDay();
    }

    private long nvl(Long value) {
        return value == null ? 0L : value;
    }

    private double round(Double value) {
        return value == null ? 0.0 : Math.round(value * 100.0) / 100.0;
    }

    private double rate(long numerator, long denominator) {
        return denominator == 0L ? 0.0 : Math.round(numerator * 10000.0 / denominator) / 10000.0;
    }
}
