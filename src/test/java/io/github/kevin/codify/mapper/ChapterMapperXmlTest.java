package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.ChapterProgressRow;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.GlobalProgressRow;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("章节进度 Mapper XML 聚合")
class ChapterMapperXmlTest {

    private static final String NAMESPACE = ChapterMapper.class.getName();

    @Test
    @DisplayName("章节查询一次连接聚合，并用 LAG 按 sort,id 派生解锁")
    void chapterProgressUsesAggregatedJoinsAndWindowUnlock() throws IOException {
        Configuration configuration = parse();
        var statement = configuration.getMappedStatement(NAMESPACE + ".selectChapterProgress");
        var boundSql = statement.getBoundSql(Map.of("userId", 7L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(ChapterProgressRow.class);
        assertThat(sql)
                .contains("LEFT JOIN learning_card lc ON lc.chapter_id = ch.id AND lc.status = 1")
                .contains("LEFT JOIN learning_record lr ON lr.card_id = lc.id")
                .contains("lr.user_id = ? AND lr.status = 'DONE'")
                .contains("COUNT(DISTINCT lc.id) AS total_cards")
                .contains("COUNT(DISTINCT lr.card_id) AS done_cards")
                .contains("WHERE ch.status = 1")
                .contains("GROUP BY ch.id, ch.name, ch.sort")
                .contains("ROW_NUMBER() OVER (ORDER BY sort, chapter_id) = 1")
                .contains("LAG(")
                .contains("OVER (ORDER BY sort, chapter_id) = 1")
                .contains("ORDER BY sort, chapter_id")
                .doesNotContain("LIMIT");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId");
    }

    @Test
    @DisplayName("全局查询在 SQL 汇总全部启用卡片与章节解锁数")
    void globalProgressUsesSqlAggregation() throws IOException {
        Configuration configuration = parse();
        var statement = configuration.getMappedStatement(NAMESPACE + ".selectGlobalProgress");
        var boundSql = statement.getBoundSql(Map.of("userId", 7L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(GlobalProgressRow.class);
        assertThat(sql)
                .contains("COUNT(DISTINCT lc.id) AS totalCards")
                .contains("COUNT(DISTINCT lr.card_id) AS doneCards")
                .contains("WHERE lc.status = 1")
                .contains("COUNT(chapters.chapterId) AS totalChapters")
                .contains("COALESCE(SUM(chapters.unlocked), 0) AS unlockedChapters")
                .contains("LAG(")
                .doesNotContain("LIMIT");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId", "userId");
    }

    private Configuration parse() throws IOException {
        MybatisConfiguration configuration = new MybatisConfiguration();
        String resource = "mapper/ChapterMapper.xml";
        try (InputStream input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        return configuration;
    }
}
