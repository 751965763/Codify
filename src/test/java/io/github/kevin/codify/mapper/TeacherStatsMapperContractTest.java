package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

@DisplayName("教师统计 SQL 口径契约")
class TeacherStatsMapperContractTest {

    private final String mapper = readMapper();

    @Test
    @DisplayName("活跃学生必须存在真实学习行为，不能把全部选课学生计为活跃")
    void overviewRequiresActualActivity() {
        String overview = statement("overview");

        assertThat(overview)
                .contains("w.id IS NOT NULL OR lr.id IS NOT NULL OR ex.id IS NOT NULL OR a.id IS NOT NULL")
                // exam 表无 course_id 列，按课程过滤考试会抛 Unknown column（曾导致教学统计页 500）
                .contains("LEFT JOIN exam ex ON ex.id = ess.exam_id\n")
                .contains("a.id = cs.assignment_id AND a.course_id = e.course_id")
                .doesNotContain("ex.course_id")
                .doesNotContain("<otherwise>1 = 1</otherwise>");
    }

    @Test
    @DisplayName("正式考试成绩按考试会话总分聚合，不读取练习记录得分")
    void examAggregateUsesSessionTotalScore() {
        String aggregate = statement("examAggregate");

        assertThat(aggregate)
                .contains("AVG(s.total_score)")
                .contains("MAX(s.total_score)")
                .contains("MIN(s.total_score)")
                .contains("COUNT(DISTINCT CASE WHEN s.total_score IS NOT NULL THEN s.user_id END)")
                .doesNotContain("exam_record", "COALESCE(r.manual_score, r.score)");
    }

    @Test
    @DisplayName("分数分布使用正式考试会话总分且排除未评分会话")
    void scoreDistributionUsesScoredSessions() {
        String distribution = statement("scoreDistribution");

        assertThat(distribution)
                .contains("SELECT s.total_score AS sc")
                .contains("s.submit_time IS NOT NULL")
                .contains("s.total_score IS NOT NULL")
                .doesNotContain("exam_record", "COALESCE(r.manual_score, r.score)");
    }

    private String statement(String id) {
        int start = mapper.indexOf("<select id=\"" + id + "\"");
        int end = mapper.indexOf("</select>", start);
        assertThat(start).isGreaterThanOrEqualTo(0);
        assertThat(end).isGreaterThan(start);
        return mapper.substring(start, end);
    }

    private String readMapper() {
        try {
            return new String(new ClassPathResource("mapper/TeacherStatsMapper.xml")
                    .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("无法读取教师统计 Mapper", e);
        }
    }
}
