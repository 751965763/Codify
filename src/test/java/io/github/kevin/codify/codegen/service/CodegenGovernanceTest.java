package io.github.kevin.codify.codegen.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import io.github.kevin.codify.codegen.controller.CodeGenController.GenerateRequest;
import io.github.kevin.codify.codegen.exception.CodegenException;
import io.github.kevin.codify.codegen.model.ColumnMeta;
import io.github.kevin.codify.codegen.model.GenerateOptions;
import io.github.kevin.codify.codegen.model.GeneratedFile;
import io.github.kevin.codify.codegen.model.TableMeta;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CodegenGovernanceTest {

    @TempDir
    Path baseDir;

    @ParameterizedTest
    @ValueSource(strings = {"", "1order", "../order", "t_order;drop", "t_order\n", "t_order'"})
    void requestValidationRejectsUnsafeTableNames(String tableName) {
        GenerateRequest request = new GenerateRequest();
        request.setTableName(tableName);

        assertThat(validate(request))
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("tableName"));
    }

    @Test
    void requestValidationCascadesIntoOptions() {
        GenerateRequest request = new GenerateRequest();
        request.setTableName("t_order_info");
        GenerateOptions options = new GenerateOptions();
        options.setPermissionPrefix("order-info:list\"");
        options.setModuleSort(-1);
        request.setOptions(options);

        assertThat(validate(request)).extracting(violation -> violation.getPropertyPath().toString())
                .contains("options.permissionPrefix", "options.moduleSort");
    }

    @Test
    void requestValidationRejectsMissingOptionsAndEmptyOutputSelection() {
        GenerateRequest missingOptions = new GenerateRequest();
        missingOptions.setTableName("t_order_info");
        missingOptions.setOptions(null);
        assertThat(validate(missingOptions))
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("options"));

        GenerateRequest noOutputs = new GenerateRequest();
        noOutputs.setTableName("t_order_info");
        GenerateOptions options = new GenerateOptions();
        options.setGenBackend(false);
        options.setGenFrontend(false);
        options.setGenSql(false);
        noOutputs.setOptions(options);
        assertThat(validate(noOutputs)).anyMatch(violation ->
                violation.getPropertyPath().toString().equals("options.atLeastOneOutputEnabled"));
    }

    @Test
    void generatorRejectsUnsafeIdentifiersBeforeWritingFiles() {
        CodeGenerator generator = new CodeGenerator(freemarkerConfig());
        TableMeta meta = table();
        meta.setTableName("t_order;drop");

        assertThatThrownBy(() -> generator.generate(meta, new GenerateOptions(), baseDir))
                .isInstanceOf(CodegenException.class).hasMessageContaining("表名");
        assertThat(baseDir).isEmptyDirectory();
    }

    @Test
    void generatorRejectsInvalidJavaFieldsAndPermissionPrefixes() {
        CodeGenerator generator = new CodeGenerator(freemarkerConfig());
        TableMeta invalidField = table();
        invalidField.getColumns().getFirst().setJavaName("class");
        assertThatThrownBy(() -> generator.generate(invalidField, new GenerateOptions(), baseDir))
                .isInstanceOf(CodegenException.class).hasMessageContaining("Java 标识符");

        GenerateOptions options = new GenerateOptions();
        options.setPermissionPrefix("order-info:list\"");
        assertThatThrownBy(() -> generator.generate(table(), options, baseDir))
                .isInstanceOf(CodegenException.class).hasMessageContaining("权限码前缀");
    }

    @Test
    void metadataStringsAreEscapedAcrossJavaVueAndSqlArtifacts() throws IOException {
        String hostile = "x'; DROP TABLE permission; -- \\\n</script>";
        TableMeta meta = table();
        meta.getColumns().get(1).setComment(hostile);
        GenerateOptions options = new GenerateOptions();
        options.setMenuName(hostile);

        List<GeneratedFile> files = new CodeGenerator(freemarkerConfig()).generate(meta, options, baseDir);
        String controller = content(files, "OrderInfoController.java");
        String service = content(files, "OrderInfoServiceImpl.java");
        String sql = content(files, "order-info_menu_permission.sql");
        String index = content(files, "index.vue");
        String form = content(files, "OrderInfoFormModal.vue");

        assertThat(controller).doesNotContain(hostile).contains("\\\\", "\\n");
        assertThat(service).doesNotContain(hostile).contains("\\n");
        assertThat(sql).doesNotContain(hostile).contains("x''; DROP TABLE permission", "\\\\", "\\n");
        assertThat(index).doesNotContain(hostile).contains("\\u003C/script\\u003E");
        assertThat(form).doesNotContain(hostile).contains("&lt;/script&gt;", "\\u003C/script\\u003E");
    }

    @Test
    void permissionSqlIsAnIdempotentReviewDraftOutsideFlywayMigrations() throws IOException {
        List<GeneratedFile> files = new CodeGenerator(freemarkerConfig())
                .generate(table(), new GenerateOptions(), baseDir);
        GeneratedFile sql = files.stream()
                .filter(file -> file.getRelativePath().endsWith("_menu_permission.sql"))
                .findFirst().orElseThrow();

        assertThat(sql.getRelativePath()).startsWith("src/main/resources/db/generated/")
                .doesNotContain("/db/migration/");
        assertThat(sql.getContent()).startsWith("-- 评审草案，不会由 Flyway 自动执行")
                .contains("START TRANSACTION;", "COMMIT;", "WHERE NOT EXISTS", "menu_id IS NULL")
                .doesNotContain("LAST_INSERT_ID", "${");
        assertThat(sql.getContent().split("INSERT INTO permission", -1)).hasSize(5);
    }

    @Test
    void mysqlStringEscapingCannotTerminateLiteral() throws Exception {
        String input = "a\\'; DROP TABLE permission; --";
        String literal = new TemplateEscapers().sqlString(input);

        assertThat(literal).isEqualTo("'a\\\\''; DROP TABLE permission; --'");
        assertThat(CCJSqlParserUtil.parseStatements("SELECT " + literal)).hasSize(1);
        assertThat(new TemplateEscapers().lineComment("safe\n*/ injection")).isEqualTo("safe * / injection");
    }

    @Test
    void javaEscapingHandlesNullQuotesBackslashesAndControlCharacters() {
        TemplateEscapers escapers = new TemplateEscapers();
        String input = "a\"\\\b\f\n\r\t" + (char) 0x01 + (char) 0x7f + "中";

        assertThat(escapers.javaString(input))
                .isEqualTo("a\\\"\\\\\\b\\f\\n\\r\\t\\u0001\\u007f中");
        assertThat(escapers.javaString(null)).isEmpty();
        assertThat(escapers.javaString("普通文本")).isEqualTo("普通文本");
    }

    @Test
    void sqlEscapingHandlesNullControlCharactersAndQuotes() {
        TemplateEscapers escapers = new TemplateEscapers();

        assertThat(escapers.sqlString("'\\\0\n\r")).isEqualTo("'''\\\\\\0\\n\\r'");
        assertThat(escapers.sqlString(null)).isEqualTo("NULL");
        assertThat(escapers.sqlString("普通文本")).isEqualTo("'普通文本'");
    }

    @Test
    void javascriptEscapingNeutralizesMarkupAndScriptSeparators() {
        TemplateEscapers escapers = new TemplateEscapers();
        String input = "'\"<>&\\\b\f\n\r\t" + (char) 0x01 + (char) 0x7f
                + (char) 0x2028 + (char) 0x2029 + "中";

        assertThat(escapers.jsString(input)).isEqualTo(
                "\\'\\\"\\u003C\\u003E\\u0026\\\\\\b\\f\\n\\r\\t\\u0001\\u007f\\u2028\\u2029中");
        assertThat(escapers.jsString(null)).isEmpty();
        assertThat(escapers.jsString("普通文本")).isEqualTo("普通文本");
    }

    @Test
    void htmlAndLineCommentEscapingHandleNullAndInjectionMarkers() {
        TemplateEscapers escapers = new TemplateEscapers();

        assertThat(escapers.htmlText("&<>\"'")).isEqualTo("&amp;&lt;&gt;&quot;&#39;");
        assertThat(escapers.htmlText(null)).isEmpty();
        assertThat(escapers.htmlText("普通文本")).isEqualTo("普通文本");
        assertThat(escapers.lineComment("a\r\nb*/c")).isEqualTo("a  b* /c");
        assertThat(escapers.lineComment(null)).isEmpty();
    }

    private static Set<ConstraintViolation<GenerateRequest>> validate(GenerateRequest request) {
        try (ValidatorFactoryHolder holder = new ValidatorFactoryHolder()) {
            return holder.validator.validate(request);
        }
    }

    private static String content(List<GeneratedFile> files, String suffix) {
        return files.stream().filter(file -> file.getRelativePath().endsWith(suffix))
                .findFirst().orElseThrow().getContent();
    }

    private static Configuration freemarkerConfig() {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodeGenerator.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        return configuration;
    }

    private static TableMeta table() {
        TableMeta meta = new TableMeta();
        meta.setTableName("t_order_info");
        meta.setTableComment("订单");
        meta.setPkgSegment("orderinfo");
        ColumnMeta id = column("id", "id", "Long", "主键", true, false);
        ColumnMeta name = column("order_no", "orderNo", "String", "订单号", false, false);
        meta.setColumns(new ArrayList<>(List.of(id, name)));
        meta.setPrimaryKey(id);
        return meta;
    }

    private static ColumnMeta column(String columnName, String javaName, String javaType,
                                     String comment, boolean primaryKey, boolean nullable) {
        ColumnMeta column = new ColumnMeta();
        column.setColumnName(columnName);
        column.setJavaName(javaName);
        column.setJavaType(javaType);
        column.setComment(comment);
        column.setPrimaryKey(primaryKey);
        column.setNullable(nullable);
        return column;
    }

    private static final class ValidatorFactoryHolder implements AutoCloseable {
        private final jakarta.validation.ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        private final Validator validator = factory.getValidator();

        @Override
        public void close() {
            factory.close();
        }
    }
}
