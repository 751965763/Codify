package io.github.kevin.codify.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import io.github.kevin.codify.mapper.projection.CourseProjection.ClassRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.CourseRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.EnrollmentRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.ImportUserRow;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("课程 Mapper XML 批量查询契约")
class CourseMapperXmlTest {

    @Test
    @DisplayName("课程列表在 SQL 完成角色范围、人数班级聚合及 id 排序")
    void courseListAggregatesAndScopesInSql() throws IOException {
        Configuration configuration = parse("EduCourseMapper");
        var statement = configuration.getMappedStatement(
                EduCourseMapper.class.getName() + ".selectVisibleCourses");
        var boundSql = statement.getBoundSql(Map.of("userId", 7L, "superAdmin", false));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(CourseRow.class);
        assertThat(sql).contains("COUNT(*) AS student_count", "COUNT(*) AS class_count",
                        "GROUP BY course_id", "COALESCE(ec.student_count, 0) AS studentCount",
                        "COALESCE(cl.class_count, 0) AS classCount", "EXISTS (",
                        "tc.user_id = ?", "e.user_id = ?", "ORDER BY c.id")
                .doesNotContain("${");
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
                .containsExactly("superAdmin", "userId", "superAdmin", "userId",
                        "superAdmin", "userId", "userId");

        String byIdSql = configuration.getMappedStatement(
                        EduCourseMapper.class.getName() + ".selectCourseById")
                .getBoundSql(Map.of("courseId", 9L, "userId", 7L, "superAdmin", true))
                .getSql().replaceAll("\\s+", " ");
        assertThat(byIdSql).contains("WHERE c.id = ?", "COUNT(*) AS student_count",
                "COUNT(*) AS class_count").doesNotContain("ORDER BY");
    }

    @Test
    @DisplayName("班级人数按 class_id 分组且保持班级 id 排序")
    void classListAggregatesStudentsInSql() throws IOException {
        Configuration configuration = parse("EduClassMapper");
        var statement = configuration.getMappedStatement(
                EduClassMapper.class.getName() + ".selectClassSummaries");
        var boundSql = statement.getBoundSql(Map.of("courseId", 9L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(ClassRow.class);
        assertThat(sql).contains("SELECT class_id, COUNT(*) AS student_count",
                        "WHERE class_id IS NOT NULL", "GROUP BY class_id",
                        "COALESCE(ec.student_count, 0) AS studentCount",
                        "WHERE cl.course_id = ?", "ORDER BY cl.id")
                .doesNotContain("${");
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
                .containsExactly("courseId");
    }

    @Test
    @DisplayName("选课名单一次连接用户班级并按选课 id 排序")
    void enrollmentListJoinsUsersAndClassesInSql() throws IOException {
        Configuration configuration = parse("EduEnrollmentMapper");
        var statement = configuration.getMappedStatement(
                EduEnrollmentMapper.class.getName() + ".selectEnrollmentRows");
        var boundSql = statement.getBoundSql(Map.of("courseId", 9L));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(EnrollmentRow.class);
        assertThat(sql).contains("LEFT JOIN `user` u ON u.id = e.user_id",
                        "LEFT JOIN edu_class cl ON cl.id = e.class_id",
                        "WHERE e.course_id = ?", "ORDER BY e.id")
                .doesNotContain("${");
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
                .containsExactly("courseId");
    }

    @Test
    @DisplayName("导入用户名批量绑定并在 SQL 判断已有选课")
    void importLookupBatchesUsernamesAndExistsCheck() throws IOException {
        Configuration configuration = parse("EduEnrollmentMapper");
        var statement = configuration.getMappedStatement(
                EduEnrollmentMapper.class.getName() + ".selectImportUsers");
        var boundSql = statement.getBoundSql(Map.of("courseId", 9L,
                "usernames", List.of("alice", "bob")));
        String sql = boundSql.getSql().replaceAll("\\s+", " ");

        assertThat(statement.getResultMaps().getFirst().getType()).isEqualTo(ImportUserRow.class);
        assertThat(sql).contains("SELECT ? AS username UNION ALL SELECT ? AS username",
                        "LEFT JOIN `user` u ON u.username = requested.username",
                        "EXISTS (", "e.course_id = ? AND e.user_id = u.id",
                        "AS alreadyEnrolled")
                .doesNotContain("${");
        assertThat(boundSql.getParameterMappings()).hasSize(3);
        assertThat(boundSql.getParameterMappings().getFirst().getProperty()).isEqualTo("courseId");
        assertThat(boundSql.getParameterMappings().subList(1, 3))
                .allMatch(mapping -> mapping.getProperty().startsWith("__frch_username_"));
    }

    private Configuration parse(String mapperName) throws IOException {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        String resource = "mapper/" + mapperName + ".xml";
        try (InputStream input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        return configuration;
    }
}
