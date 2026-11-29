package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import java.io.IOException;
import java.io.InputStream;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Mapper XML 解析")
class MapperXmlTest {

    @Test
    @DisplayName("排行榜 XML 可被 MyBatis 解析并注册全部语句")
    void rankingXml_statementsAreRegistered() throws IOException {
        MybatisConfiguration configuration = new MybatisConfiguration();
        parse("mapper/ExamRecordMapper.xml", configuration);
        parse("mapper/PracticeSessionMapper.xml", configuration);
        parse("mapper/CodeSubmissionMapper.xml", configuration);
        parse("mapper/LearningCardMapper.xml", configuration);
        parse("mapper/LearningRecordMapper.xml", configuration);

        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.ExamRecordMapper.rankList")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.ExamRecordMapper.listRankRecords")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.PracticeSessionMapper.rankList")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.PracticeSessionMapper.listByUser")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.CodeSubmissionMapper.selectDetailsByAssignment")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.CodeSubmissionMapper.countAttemptsByCourseAndUser")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.LearningCardMapper.selectCardPage")).isTrue();
        assertThat(configuration.hasStatement(
                "io.github.kevin.codify.mapper.LearningRecordMapper.selectMaxAccumulatedDurationSec")).isTrue();
    }

    private void parse(String resource, MybatisConfiguration configuration) throws IOException {
        try (InputStream input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
    }
}
