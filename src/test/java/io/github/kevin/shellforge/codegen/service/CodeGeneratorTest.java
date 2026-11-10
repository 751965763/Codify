package io.github.kevin.shellforge.codegen.service;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import io.github.kevin.shellforge.codegen.model.ColumnMeta;
import io.github.kevin.shellforge.codegen.model.GenerateOptions;
import io.github.kevin.shellforge.codegen.model.GeneratedFile;
import io.github.kevin.shellforge.codegen.model.TableMeta;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CodeGenerator} 纯单测（无 Spring 上下文 / 无 DB）。
 *
 * <p>手动构建 Thymeleaf / Freemarker 模板引擎（对齐 {@code CodegenTemplateConfig}），
 * 在内存中构造 {@link TableMeta} + {@link GenerateOptions}，调用
 * {@link CodeGenerator#generate} 验证 13 个模板（classpath {@code /templates/codegen/}）
 * 可正确渲染出实体 / 权限 SQL / 前端 API 等关键产物。
 *
 * <p>本测试仅要求编译通过；模板文件由其它并行任务写入
 * {@code src/main/resources/templates/codegen/}，运行时需它们存在于 classpath 方能通过。
 */
class CodeGeneratorTest {

    /** 构造与 {@code CodegenTemplateConfig.codegenThymeleafEngine()} 一致的 Thymeleaf 引擎。 */
    private static SpringTemplateEngine buildThymeleafEngine() {
        SpringTemplateEngine engine = new SpringTemplateEngine();
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/codegen/");
        resolver.setSuffix(".ftl");
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        engine.setTemplateResolver(resolver);
        return engine;
    }

    /** 构造与 {@code CodegenTemplateConfig.codegenFreemarkerConfig()} 一致的 Freemarker 配置。 */
    private static Configuration buildFreemarkerConfig() {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodeGenerator.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        return configuration;
    }

    /** 构造一张带审计字段、自增主键的订单表内存元数据。 */
    private static TableMeta buildOrderTable() {
        TableMeta meta = new TableMeta();
        meta.setTableName("t_order_info");
        meta.setTableComment("订单");
        meta.setPkgSegment("orderinfo");
        meta.setHasAudit(true);

        List<ColumnMeta> columns = new ArrayList<>();

        ColumnMeta id = new ColumnMeta();
        id.setColumnName("id");
        id.setJavaName("id");
        id.setJavaType("Long");
        id.setComment("主键");
        id.setPrimaryKey(true);
        id.setAutoIncrement(true);
        id.setNullable(false);
        columns.add(id);

        ColumnMeta orderNo = new ColumnMeta();
        orderNo.setColumnName("order_no");
        orderNo.setJavaName("orderNo");
        orderNo.setJavaType("String");
        orderNo.setComment("订单号");
        orderNo.setPrimaryKey(false);
        orderNo.setNullable(false);
        columns.add(orderNo);

        ColumnMeta amount = new ColumnMeta();
        amount.setColumnName("amount");
        amount.setJavaName("amount");
        amount.setJavaType("BigDecimal");
        amount.setComment("金额");
        amount.setPrimaryKey(false);
        amount.setNullable(true);
        columns.add(amount);

        ColumnMeta status = new ColumnMeta();
        status.setColumnName("status");
        status.setJavaName("status");
        status.setJavaType("Integer");
        status.setComment("状态");
        status.setPrimaryKey(false);
        status.setNullable(true);
        columns.add(status);

        ColumnMeta createdAt = new ColumnMeta();
        createdAt.setColumnName("created_at");
        createdAt.setJavaName("createdAt");
        createdAt.setJavaType("LocalDateTime");
        createdAt.setComment("创建时间");
        createdAt.setPrimaryKey(false);
        createdAt.setNullable(true);
        createdAt.setAuditField(true);
        columns.add(createdAt);

        ColumnMeta updatedAt = new ColumnMeta();
        updatedAt.setColumnName("updated_at");
        updatedAt.setJavaName("updatedAt");
        updatedAt.setJavaType("LocalDateTime");
        updatedAt.setComment("更新时间");
        updatedAt.setPrimaryKey(false);
        updatedAt.setNullable(true);
        updatedAt.setAuditField(true);
        columns.add(updatedAt);

        meta.setColumns(columns);
        meta.setPrimaryKey(id);
        return meta;
    }

    @Test
    void generate_rendersEntitySqlAndApiFromTemplates() throws Exception {
        SpringTemplateEngine thymeleafEngine = buildThymeleafEngine();
        Configuration freemarkerConfig = buildFreemarkerConfig();
        CodeGenerator generator = new CodeGenerator(thymeleafEngine, freemarkerConfig);

        TableMeta meta = buildOrderTable();
        GenerateOptions opts = new GenerateOptions(); // 默认值：后端/前端/SQL 均生成，不覆盖

        Path baseDir = Path.of("target/codegen-test");
        // 清理上次运行残留：overwrite=false 语义下旧产物会被标记跳过、内容为占位文本，导致断言失真
        if (java.nio.file.Files.exists(baseDir)) {
            try (java.util.stream.Stream<Path> walk = java.nio.file.Files.walk(baseDir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        java.nio.file.Files.delete(path);
                    } catch (java.io.IOException ignored) {
                        // 删除失败不影响断言（目录不可写时写盘阶段会另行暴露）
                    }
                });
            }
        }
        List<GeneratedFile> files = generator.generate(meta, opts, baseDir);

        // 1. 至少渲染出一部分产物
        assertFalse(files.isEmpty(), "应至少渲染出一个文件");

        // 2. 实体类：包含类名与 HasAudit 接口（hasAudit=true）
        GeneratedFile entity = files.stream()
                .filter(f -> f.getRelativePath().endsWith("OrderInfo.java"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少实体文件 OrderInfo.java"));
        String entityContent = entity.getContent();
        assertTrue(entityContent.contains("class OrderInfo"),
                "实体源码应包含 class OrderInfo");
        assertTrue(entityContent.contains("implements HasAudit"),
                "存在审计字段时实体应 implements HasAudit");

        // 3. 权限 SQL：包含 INSERT 语句与权限码前缀 order-info:list
        GeneratedFile sql = files.stream()
                .filter(f -> f.getRelativePath().endsWith("order-info_menu_permission.sql"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少权限 SQL 文件"));
        String sqlContent = sql.getContent();
        assertTrue(sqlContent.contains("INSERT INTO permission"),
                "权限 SQL 应包含 INSERT INTO permission");
        assertTrue(sqlContent.contains("order-info:list"),
                "权限 SQL 应包含权限码 order-info:list");

        // 4. 前端 API ts：包含分页函数名 pageOrderInfos
        GeneratedFile api = files.stream()
                .filter(f -> f.getRelativePath().endsWith("order-info.ts"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少前端 API 文件 order-info.ts"));
        assertTrue(api.getContent().contains("pageOrderInfos"),
                "前端 API 应包含分页函数 pageOrderInfos");

        // 5. （可选）控制器：受 @SaCheckPermission("order-info:list") 保护
        files.stream()
                .filter(f -> f.getRelativePath().endsWith("OrderInfoController.java"))
                .findFirst()
                .ifPresent(controller -> assertTrue(
                        controller.getContent().contains("@SaCheckPermission(\"order-info:list\")"),
                        "后端控制器应声明 @SaCheckPermission(\"order-info:list\")"));
    }
}
