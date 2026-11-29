package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.BoundSql;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("学习卡片 Mapper SQL")
class LearningCardMapperXmlTest {

    @Test
    @DisplayName("分页筛选使用 EXISTS 且外部参数全部绑定")
    void cardPageUsesBoundExistsFilter() throws IOException {
        MybatisConfiguration configuration = parse("mapper/LearningCardMapper.xml");
        BoundSql boundSql = configuration.getMappedStatement(
                        "io.github.kevin.codify.mapper.LearningCardMapper.selectCardPage")
                .getBoundSql(Map.of("userId", 8L, "knowledgePointId", 9L,
                        "difficulty", "EASY", "tag", "tag", "chapterId", 3L));

        assertThat(boundSql.getSql().replaceAll("\\s+", " ")).contains(
                "FROM learning_card c", "EXISTS", "card_knowledge_point",
                "lr.user_id = ?", "c.difficulty = ?", "c.tags LIKE CONCAT('%', ?, '%')",
                "c.chapter_id = ?", "ORDER BY c.id DESC").doesNotContain("${");
        assertThat(boundSql.getParameterMappings()).extracting(mapping -> mapping.getProperty())
                .containsExactly("userId", "knowledgePointId", "difficulty", "tag", "chapterId");
    }

    @Test
    @DisplayName("最大累计时长在数据库聚合")
    void maximumDurationUsesSqlAggregation() throws IOException {
        MybatisConfiguration configuration = parse("mapper/LearningRecordMapper.xml");
        BoundSql boundSql = configuration.getMappedStatement(
                        "io.github.kevin.codify.mapper.LearningRecordMapper.selectMaxAccumulatedDurationSec")
                .getBoundSql(Map.of("cardId", 7L));

        assertThat(boundSql.getSql().replaceAll("\\s+", " ")).contains(
                "COALESCE(MAX(accumulated_duration_sec), 0)", "card_id = ?").doesNotContain("${");
    }

    private MybatisConfiguration parse(String resource) throws IOException {
        MybatisConfiguration configuration = new MybatisConfiguration();
        try (InputStream input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        return configuration;
    }
}
