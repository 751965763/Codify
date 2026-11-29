package io.github.kevin.codify;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("审计列迁移契约")
class AuditMigrationTest {

    private static final Pattern ALTER_TABLE = Pattern.compile(
            "ALTER TABLE\\s+(\\w+)(.*?);", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    @Test
    @DisplayName("V11 只追加或调整审计相关结构，并为所有变更列保留注释")
    void auditMigrationIsAdditiveAndDocumented() throws Exception {
        String sql = Files.readString(Path.of(
                "src/main/resources/db/migration/V11__complete_incremental_audit_columns.sql"));

        assertThat(sql).doesNotContain("DROP TABLE", "DROP COLUMN", "TRUNCATE", "DELETE FROM");
        Matcher matcher = ALTER_TABLE.matcher(sql);
        List<String> tables = new java.util.ArrayList<>();
        while (matcher.find()) {
            String table = matcher.group(1);
            String body = matcher.group(2);
            tables.add(table);
            assertThat(body).as("%s 必须保留或补齐更新时间", table).contains("updated_at");
            if (!table.equals("edu_course")) {
                assertThat(body).as("%s 必须补齐创建时间", table).contains("created_at");
            }
            assertThat(body).as("%s 的每个字段定义必须带注释", table)
                    .doesNotContain("ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;");
            for (String line : body.lines()
                    .filter(value -> value.contains("COLUMN") || value.contains("column")).toList()) {
                assertThat(line).as("%s 字段定义必须带注释", table).contains("COMMENT");
            }
        }
        assertThat(tables).containsExactlyInAnyOrder(
                "edu_course", "edu_class", "edu_enrollment", "edu_teacher_course", "sys_refresh_token",
                "ws_workspace", "browser_error", "ws_session", "code_snapshot", "edu_assignment",
                "code_submission", "sys_message", "help_request", "share_link", "share_comment",
                "page_capture", "sys_config", "ssh_known_host");
    }
}
