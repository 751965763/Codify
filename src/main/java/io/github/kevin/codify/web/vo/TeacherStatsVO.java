package io.github.kevin.codify.web.vo;

import java.util.List;

public final class TeacherStatsVO {

    private TeacherStatsVO() {
    }

    public record TeacherStatsSummaryVO(
            Long courseId,
            String courseName,
            Long classId,
            String className,
            String range,
            Integer passLine,
            OverviewVO overview,
            ProgressVO progress,
            ExamVO exam,
            PracticeVO practice,
            List<TrendPointVO> trend) {
    }

    /** 提交趋势点：date 为 yyyy-MM-dd（月度聚合时为 yyyy-MM）。 */
    public record TrendPointVO(String date, long submissions, long lateCount) {
    }

    public record OverviewVO(long studentCount, long activeCount) {
    }

    public record ChapterRateVO(Long chapterId, String chapterName, double completionRate) {
    }

    public record ProgressVO(double chapterCompletionRate, List<ChapterRateVO> chapters) {
    }

    public record ScoreBucketVO(String label, long count) {
    }

    public record ExamVO(
            double attendanceRate,
            double passRate,
            double avgScore,
            double maxScore,
            double minScore,
            long scoredCount,
            List<ScoreBucketVO> distribution) {
    }

    public record PracticeVO(long submissionCount, double avgSubmissions, long lateCount) {
    }

    public record ClassOptionVO(Long id, String name) {
    }
}
