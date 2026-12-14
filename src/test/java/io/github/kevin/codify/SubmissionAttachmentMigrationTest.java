package io.github.kevin.codify;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("V23 作业附件迁移：表结构、索引与镜像")
class SubmissionAttachmentMigrationTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V23__submission_attachment.sql");
    private static final Path SQL_MIRROR = Path.of("SQL/24_submission_attachment.sql");

    @Test
    @DisplayName("迁移建表并保留「临时态 + 绑定提交」两段生命周期")
    void migrationCreatesAttachmentTable() throws IOException {
        String sql = read(MIGRATION);

        assertThat(sql).contains("CREATE TABLE IF NOT EXISTS `edu_submission_attachment`");
        assertThat(sql).contains("`submission_id` BIGINT NULL");
        assertThat(sql).contains("`uploader_id` BIGINT NOT NULL");
        assertThat(sql).contains("`preview_kind` VARCHAR(16) NOT NULL");
        assertThat(sql).contains("idx_esa_submission", "idx_esa_uploader", "idx_esa_temp");
        assertThat(sql).as("附件表不改动 code_submission，提交模型保持不变")
                .doesNotContain("ALTER TABLE `code_submission`");
        assertThat(sql).as("简化版脚本会静默吞掉列定位异常，禁止写 AFTER")
                .doesNotContain("AFTER `");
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
