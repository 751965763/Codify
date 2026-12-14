package io.github.kevin.codify;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("V22 学生分组迁移：表结构、唯一约束与权限种子")
class StudentGroupMigrationTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V22__student_group.sql");
    private static final Path SQL_MIRROR = Path.of("SQL/23_student_group.sql");

    @Test
    @DisplayName("迁移建齐五张表并给提交单补分组列")
    void migrationCreatesGroupTablesAndSubmissionColumns() throws IOException {
        String sql = read(MIGRATION);

        assertThat(sql).contains(
                "CREATE TABLE IF NOT EXISTS `edu_group`",
                "CREATE TABLE IF NOT EXISTS `edu_group_member`",
                "CREATE TABLE IF NOT EXISTS `edu_assignment_target`",
                "CREATE TABLE IF NOT EXISTS `edu_group_grade`",
                "CREATE TABLE IF NOT EXISTS `edu_group_grade_member`");
        assertThat(sql).contains("uk_edu_group_course_user", "uk_edu_group_member",
                "uk_edu_assignment_target", "uk_edu_group_grade", "uk_edu_group_grade_member");
        assertThat(sql).contains("ALTER TABLE `code_submission`",
                "`group_id` BIGINT NULL", "`score_source` VARCHAR(16) NULL");
        assertThat(sql).as("简化版脚本会静默吞掉列定位异常，禁止写 AFTER")
                .doesNotContain("AFTER `");
    }

    @Test
    @DisplayName("权限码与菜单路径全量落地，且只授予教学管理角色")
    void migrationSeedsPermissionsAndMenu() throws IOException {
        String sql = read(MIGRATION);

        assertThat(sql).contains("'/student-groups'", "'codify/group/manage/index'");
        assertThat(sql).contains(
                "'edu:group:list'", "'edu:group:add'", "'edu:group:edit'",
                "'edu:group:remove'", "'edu:group:member:add'", "'edu:group:member:remove'");
        assertThat(sql).contains("managed_role.code IN ('super-admin', 'teacher')");
        assertThat(sql).contains("NOT EXISTS (SELECT 1 FROM permission existing");
    }

    @Test
    @DisplayName("SQL 目录镜像与 Flyway 迁移完全一致")
    void sqlMirrorMatchesFlywayMigration() throws IOException {
        assertThat(read(SQL_MIRROR)).isEqualTo(read(MIGRATION));
    }

    private static String read(Path path) throws IOException {
        assertThat(path).as("文件必须存在：" + path).exists();
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        return String.join("\n", lines);
    }
}
