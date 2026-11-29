package io.github.kevin.codify.codegen.service;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import io.github.kevin.codify.codegen.model.ColumnMeta;
import io.github.kevin.codify.codegen.model.GenerateOptions;
import io.github.kevin.codify.codegen.model.GeneratedFile;
import io.github.kevin.codify.codegen.model.TableMeta;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** codegen「生成即编译」验收：真实 FreeMarker 渲染后由 JDK 编译 9 个 Java 产物。 */
@DisplayName("codegen 生成物可编译：9 个后端产物交给 javac 实际编译")
class CodegenCompilationTest {

    private static final int EXPECTED_BACKEND_FILES = 9;

    @Test
    void generatedBackendSourcesCompile() throws IOException {
        Path workDir = Path.of("target/codegen-compile");
        deleteRecursively(workDir);

        CodeGenerator generator = new CodeGenerator(buildFreemarkerConfig());
        GenerateOptions opts = new GenerateOptions();
        opts.setGenBackend(true);
        opts.setGenFrontend(false);
        opts.setGenSql(false);
        opts.setOverwrite(true);

        List<GeneratedFile> files = generator.generate(buildSettleTable(), opts, workDir);
        List<Path> javaFiles = files.stream()
                .filter(f -> f.getRelativePath().endsWith(".java"))
                .filter(f -> !f.isSkipped())
                .map(f -> workDir.resolve(f.getRelativePath()))
                .toList();

        assertThat(javaFiles).as("后端应产出 9 个 Java 文件").hasSize(EXPECTED_BACKEND_FILES);
        assertThat(files).allSatisfy(file ->
                assertThat(file.getRelativePath()).doesNotContain("/generated/"));
        for (Path javaFile : javaFiles) {
            assertThat(javaFile).as("生成物必须已落盘: %s", javaFile).exists();
        }

        Path classesDir = workDir.resolve("classes");
        Files.createDirectories(classesDir);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("编译验收需要 JDK").isNotNull();

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        boolean compiled;
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjectsFromPaths(javaFiles);
            List<String> compilerOptions = List.of(
                    "-proc:full",
                    "-classpath", System.getProperty("java.class.path"),
                    "-d", classesDir.toString(),
                    "-encoding", "UTF-8",
                    "-nowarn");
            compiled = compiler.getTask(null, fileManager, diagnostics,
                    compilerOptions, null, units).call();
        }

        String errors = diagnostics.getDiagnostics().stream()
                .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                .map(CodegenCompilationTest::format)
                .collect(Collectors.joining(System.lineSeparator()));

        assertThat(compiled)
                .as("codegen 生成物必须可直接编译，编译错误如下：%n%s", errors)
                .isTrue();
        assertThat(errors).isEmpty();
    }

    private static String format(Diagnostic<? extends JavaFileObject> diagnostic) {
        if (diagnostic.getSource() == null) {
            return diagnostic.getMessage(Locale.ROOT);
        }
        URI uri = diagnostic.getSource().toUri();
        return Path.of(uri).getFileName() + ":" + diagnostic.getLineNumber()
                + " " + diagnostic.getMessage(Locale.ROOT);
    }

    private static Configuration buildFreemarkerConfig() {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodeGenerator.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        return configuration;
    }

    /** 覆盖主键、String、BigDecimal、status 与 created_at / updated_at 审计字段。 */
    private static TableMeta buildSettleTable() {
        TableMeta meta = new TableMeta();
        meta.setTableName("t_settle_bill");
        meta.setTableComment("结算单\"\\\n");
        meta.setPkgSegment("settlebill");
        meta.setHasAudit(true);

        List<ColumnMeta> columns = new ArrayList<>();
        columns.add(column("id", "id", "Long", "主键", true, true, false, false));
        columns.add(column("bill_no", "billNo", "String", "单据号", false, false, false, false));
        columns.add(column("amount", "amount", "BigDecimal", "金额", false, true, false, false));
        columns.add(column("status", "status", "Integer", "状态", false, true, false, false));
        columns.add(column("created_at", "createdAt", "LocalDateTime", "创建时间",
                false, true, false, true));
        columns.add(column("updated_at", "updatedAt", "LocalDateTime", "更新时间",
                false, true, false, true));

        meta.setColumns(columns);
        meta.setPrimaryKey(columns.getFirst());
        return meta;
    }

    private static ColumnMeta column(String columnName, String javaName, String javaType,
                                     String comment, boolean primaryKey, boolean nullable,
                                     boolean autoIncrement, boolean auditField) {
        ColumnMeta col = new ColumnMeta();
        col.setColumnName(columnName);
        col.setJavaName(javaName);
        col.setJavaType(javaType);
        col.setComment(comment);
        col.setPrimaryKey(primaryKey);
        col.setNullable(nullable);
        col.setAutoIncrement(autoIncrement);
        col.setAuditField(auditField);
        return col;
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
