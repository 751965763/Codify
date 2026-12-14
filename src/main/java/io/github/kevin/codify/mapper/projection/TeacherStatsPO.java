package io.github.kevin.codify.mapper.projection;

import lombok.Getter;
import lombok.Setter;

/**
 * 教师班级视图统计的聚合投影。
 *
 * <p>仅供 TeacherStatsMapper.xml 的 resultType 使用，由 Service 层组装为对外 VO，
 * 禁止外泄到 web 层（分层规约 §2.1）。
 */
public final class TeacherStatsPO {

    private TeacherStatsPO() {
    }

    /** A1 学生数 / A2 活跃学生数。 */
    @Getter
    @Setter
    public static class OverviewRow {
        private Long studentCount;
        private Long activeCount;
    }

    /** B1 章节完成明细。 */
    @Getter
    @Setter
    public static class ChapterRow {
        private Long chapterId;
        private String chapterName;
        private Long doneCount;
    }

    /** C1 参考率 + C2 通过人数 + C3 平均分/最高/最低。 */
    @Getter
    @Setter
    public static class ExamAggRow {
        private Long attendanceCount;
        private Long scoredCount;
        private Long passCount;
        private Double avgScore;
        private Double maxScore;
        private Double minScore;
    }

    /** C4 分数分布桶。 */
    @Getter
    @Setter
    public static class ScoreBucketRow {
        private String label;
        private Long count;
    }

    /** D1 作业提交次数与迟交数。 */
    @Getter
    @Setter
    public static class PracticeRow {
        private Long submissionCount;
        private Long lateCount;
    }

    /** D2 按日提交曲线（date 为 yyyy-MM-dd）。 */
    @Getter
    @Setter
    public static class TrendRow {
        private String date;
        private Long submissions;
        private Long lateCount;
    }

    /** 班级筛选器选项。 */
    @Getter
    @Setter
    public static class ClassOptionRow {
        private Long id;
        private String name;
    }

    /** 课程/班级名称上下文。 */
    @Getter
    @Setter
    public static class ContextRow {
        private String courseName;
        private String className;
    }
}
