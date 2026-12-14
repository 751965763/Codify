package io.github.kevin.codify.mapper;

import io.github.kevin.codify.mapper.projection.TeacherStatsPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 教师班级视图统计 Mapper。
 *
 * <p>所有口径 SQL 集中在 {@code resources/mapper/TeacherStatsMapper.xml}，
 * 一次查询完成班级级聚合，避免在循环中按 id 查询（规约 §4.3）。
 */
@Mapper
public interface TeacherStatsMapper {

    /** 教师任课关系校验：返回该教师任教该课程的记录数。 */
    long countTeachingCourse(@Param("teacherId") Long teacherId, @Param("courseId") Long courseId);

    /** 教师任教的首门课程 id（courseId 缺省时的兜底）。 */
    Long firstTeachingCourseId(@Param("teacherId") Long teacherId);

    /** 管理员视图的首门课程 id。 */
    Long firstCourseId();

    /** 课程存在性校验。 */
    long countCourse(@Param("courseId") Long courseId);

    /** 班级归属校验：返回该班级是否属于指定课程。 */
    long countClassInCourse(@Param("courseId") Long courseId, @Param("classId") Long classId);

    /** 课程/班级名称上下文。 */
    TeacherStatsPO.ContextRow context(@Param("courseId") Long courseId, @Param("classId") Long classId);

    /** 班级筛选器选项（仅教师任课课程下的班级）。 */
    List<TeacherStatsPO.ClassOptionRow> listClasses(
            @Param("teacherId") Long teacherId, @Param("courseId") Long courseId);

    /** A1 学生数 + A2 活跃学生数。 */
    TeacherStatsPO.OverviewRow overview(
            @Param("teacherId") Long teacherId,
            @Param("courseId") Long courseId,
            @Param("classId") Long classId,
            @Param("start") LocalDateTime start);

    /** B1 章节完成明细（含零完成章节）。 */
    List<TeacherStatsPO.ChapterRow> chapterCompletion(
            @Param("courseId") Long courseId,
            @Param("classId") Long classId);

    /** C1/C2/C3 考试聚合（参考人数、通过人数、平均分/最高/最低）。 */
    TeacherStatsPO.ExamAggRow examAggregate(
            @Param("courseId") Long courseId,
            @Param("classId") Long classId,
            @Param("examId") Long examId,
            @Param("start") LocalDateTime start,
            @Param("passLine") Integer passLine);

    /** C4 分数分布。 */
    List<TeacherStatsPO.ScoreBucketRow> scoreDistribution(
            @Param("courseId") Long courseId,
            @Param("classId") Long classId,
            @Param("examId") Long examId,
            @Param("start") LocalDateTime start);

    /** D1 作业提交次数与迟交数。 */
    TeacherStatsPO.PracticeRow practice(
            @Param("courseId") Long courseId,
            @Param("classId") Long classId,
            @Param("start") LocalDateTime start);

    /** D2 按日提交曲线（提交次数 + 迟交次数）。 */
    List<TeacherStatsPO.TrendRow> submissionTrend(
            @Param("courseId") Long courseId,
            @Param("classId") Long classId,
            @Param("start") LocalDateTime start);
}
