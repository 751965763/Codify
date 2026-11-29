package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.ChapterRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.QuestionRow;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.ParameterMapping;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("题目查询 Mapper XML 过滤与聚合")
class ExamQuestionMapperXmlTest {

    private static final String NAMESPACE = ExamQuestionMapper.class.getName();

    @Test
    @DisplayName("上线列表在 SQL 内完成公开、组织和私有可见性过滤")
    void onlineListPushesVisibilityIntoExists() throws IOException {
        var boundSql = sql("selectOnlineQuestions", Map.of("userId", 7L, "orgId", 9L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(sql)
                .contains("q.is_online = 1")
                .contains("q.visible_scope IS NULL OR q.visible_scope = 'PUBLIC'")
                .contains("q.visible_scope = 'PRIVATE' AND q.created_by = ?")
                .contains("q.visible_scope = 'ORGANIZATION' AND EXISTS")
                .contains("eqo.exam_question_id = q.id AND eqo.org_id = ?")
                .contains("LEFT JOIN chapter ch ON ch.id = q.chapter_id")
                .contains("ORDER BY q.id DESC")
                .doesNotContain("LIMIT");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId", "orgId");
    }

    @Test
    @DisplayName("章节查询过滤空章节并用 COUNT(DISTINCT)、LAG 和未分类 EXISTS 完成聚合")
    void chapterListAggregatesCountsUnlockAndUnclassifiedInSql() throws IOException {
        var statement = parse().getMappedStatement(NAMESPACE + ".selectOnlineChapterQuestions");
        var boundSql = statement.getBoundSql(Map.of("userId", 7L, "orgId", 9L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(ChapterRow.class);
        assertThat(statement.getResultMaps().getFirst().getResultMappings())
                .anyMatch(mapping -> "questions".equals(mapping.getProperty()));
        assertThat(sql)
                .contains("WHERE ch.status = 1")
                .contains("COUNT(DISTINCT vq.id) AS total_questions")
                .contains("WHEN er.status IN ('SUBMITTED', 'GRADED') THEN er.question_id")
                .contains("COUNT(DISTINCT CASE")
                .contains("ROW_NUMBER() OVER (ORDER BY sort, chapter_id) = 1")
                .contains("LAG(")
                .contains("total_questions > 0 AND total_questions = completed_questions")
                .contains("q.chapter_id IS NULL OR NOT EXISTS")
                .contains("active_ch.id = q.chapter_id AND active_ch.status = 1")
                .contains("HAVING COUNT(DISTINCT vq.id) > 0")
                .contains("'未分类' AS chapter_name")
                .contains("2147483647 AS sort")
                .contains("UNION ALL");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .contains("userId", "orgId");
    }

    @Test
    @DisplayName("管理分页使用绑定筛选参数，组织关联按题目 ID 批量读取")
    void managementPageAndOrgEnrichmentUseBoundParameters() throws IOException {
        MybatisConfiguration configuration = parse();
        var pageSql = configuration.getMappedStatement(NAMESPACE + ".selectQuestionPage")
                .getBoundSql(Map.of("keyword", "网络", "difficulty", "EASY",
                        "isOnline", true, "chapterId", 3L, "questionType", "HANDS_ON"))
                .getSql().replaceAll("\\s+", " ");
        var orgSql = configuration.getMappedStatement(NAMESPACE + ".selectOrgsByQuestionIds")
                .getBoundSql(Map.of("questionIds", List.of(1L, 2L)))
                .getSql().replaceAll("\\s+", " ");

        assertThat(pageSql)
                .contains("q.title LIKE CONCAT('%', ?, '%')")
                .contains("q.difficulty = ?")
                .contains("q.is_online = ?")
                .contains("q.chapter_id = ?")
                .contains("q.question_type = ?")
                .contains("ORDER BY q.id DESC")
                .doesNotContain("${");
        assertThat(orgSql)
                .contains("WHERE exam_question_id IN")
                .contains("ORDER BY exam_question_id, org_id")
                .doesNotContain("${");
    }

    @Test
    @DisplayName("练习详情返回上线标志和 SQL 可见性，不依赖逐题组织计数")
    void practiceViewUsesSingleVisibilityProjection() throws IOException {
        var statement = parse().getMappedStatement(NAMESPACE + ".selectPracticeQuestion");
        var boundSql = statement.getBoundSql(Map.of("id", 4L, "userId", 7L, "orgId", 9L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(QuestionRow.class);
        assertThat(sql)
                .contains("CASE WHEN q.is_online = 1 AND")
                .contains("THEN 1 ELSE 0 END AS visible")
                .contains("WHERE q.id = ?")
                .contains("EXISTS")
                .doesNotContain("LIMIT");
    }

    private org.apache.ibatis.mapping.BoundSql sql(String statementId, Map<String, Object> params)
            throws IOException {
        return parse().getMappedStatement(NAMESPACE + "." + statementId).getBoundSql(params);
    }

    private MybatisConfiguration parse() throws IOException {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        String resource = "mapper/ExamQuestionMapper.xml";
        try (InputStream input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        return configuration;
    }
}
