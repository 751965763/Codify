package io.github.kevin.codify.codegen.service;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import io.github.kevin.codify.codegen.model.ColumnMeta;
import io.github.kevin.codify.codegen.model.GenerateOptions;
import io.github.kevin.codify.codegen.model.GeneratedFile;
import io.github.kevin.codify.codegen.model.TableMeta;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link CodeGenerator} 纯单测：真实 FreeMarker 渲染，无 Spring 上下文 / 无 DB。 */
class CodeGeneratorTest {

    private static final List<String> TEMPLATE_NAMES = List.of(
            "entity.java.ftl", "mapper.java.ftl", "service.java.ftl", "serviceImpl.java.ftl",
            "controller.java.ftl", "dto.java.ftl", "createRequest.java.ftl",
            "updateRequest.java.ftl", "convertMapper.java.ftl", "index.vue.ftl",
            "formModal.vue.ftl", "api.ts.ftl", "menu_permission.sql.ftl");

    @TempDir
    Path baseDir;

    private static Configuration buildFreemarkerConfig() {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_33);
        configuration.setClassForTemplateLoading(CodeGenerator.class, "/templates/codegen");
        configuration.setDefaultEncoding("UTF-8");
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        return configuration;
    }

    @Test
    void generate_rendersEntitySqlAndApiFromTemplates() throws IOException {
        CodeGenerator generator = new CodeGenerator(buildFreemarkerConfig());
        List<GeneratedFile> files = generator.generate(buildOrderTable(), new GenerateOptions(), baseDir);

        assertEquals(13, files.size(), "默认应渲染全部 13 个模板");
        assertTrue(files.stream().noneMatch(GeneratedFile::isSkipped), "临时目录中的产物不应被跳过");

        Set<String> backendPaths = files.stream()
                .filter(f -> f.getType() == GeneratedFile.FileType.JAVA)
                .map(GeneratedFile::getRelativePath)
                .collect(Collectors.toSet());
        assertEquals(Set.of(
                "src/main/java/io/github/kevin/codify/entity/OrderInfo.java",
                "src/main/java/io/github/kevin/codify/mapper/OrderInfoMapper.java",
                "src/main/java/io/github/kevin/codify/service/OrderInfoService.java",
                "src/main/java/io/github/kevin/codify/service/impl/OrderInfoServiceImpl.java",
                "src/main/java/io/github/kevin/codify/web/controller/OrderInfoController.java",
                "src/main/java/io/github/kevin/codify/web/dto/resp/OrderInfoDTO.java",
                "src/main/java/io/github/kevin/codify/web/dto/req/OrderInfoCreateRequest.java",
                "src/main/java/io/github/kevin/codify/web/dto/req/OrderInfoUpdateRequest.java",
                "src/main/java/io/github/kevin/codify/converter/OrderInfoConvertMapper.java"),
                backendPaths, "9 个后端产物必须直接落到分层包");
        assertTrue(backendPaths.stream().noneMatch(p -> p.contains("/generated/")),
                "后端生成物不得落在 generated 包");

        for (GeneratedFile file : files) {
            assertTrue(baseDir.resolve(file.getRelativePath()).toFile().isFile(),
                    "生成物必须已落盘: " + file.getRelativePath());
            assertFalse(file.getContent().contains("<th:") || file.getContent().contains("</th:"),
                    "生成物不得残留 Thymeleaf 指令");
        }

        GeneratedFile entity = fileEndingWith(files, "OrderInfo.java");
        assertTrue(entity.getContent().contains("package io.github.kevin.codify.entity;"));
        assertTrue(entity.getContent().contains("class OrderInfo"),
                "实体源码应包含 class OrderInfo");
        assertTrue(entity.getContent().contains("implements HasAudit"),
                "存在审计字段时实体应 implements HasAudit");
        assertTrue(entity.getContent().contains("private BigDecimal amount;"));
        assertTrue(entity.getContent().contains("private LocalDateTime createdAt;"));
        assertTrue(entity.getContent().contains("private LocalDateTime updatedAt;"));

        GeneratedFile service = fileEndingWith(files, "OrderInfoService.java");
        assertTrue(service.getContent().contains("PageResult<OrderInfoDTO> page("),
                "Service 公共分页 API 必须返回 PageResult");
        assertFalse(service.getContent().contains("IPage"),
                "Service 公共 API 不得暴露 IPage");
        assertFalse(service.getContent().contains("LambdaQueryWrapper"),
                "Service 公共 API 不得暴露 LambdaQueryWrapper");

        GeneratedFile serviceImpl = fileEndingWith(files, "OrderInfoServiceImpl.java");
        assertTrue(serviceImpl.getContent().contains("IPage<OrderInfo> entityPage = page(current, size, wrapper);"),
                "生成实现必须复用基类分页上限");
        assertTrue(serviceImpl.getContent().contains("PageResult.of(entityPage.convert(this::toDTO))"),
                "实现内部应将 IPage 转为 PageResult");
        assertTrue(serviceImpl.getContent().contains("super(baseMapper);"),
                "生成实现必须显式注入主 Mapper");
        assertTrue(serviceImpl.getContent().contains("entity.setStatus(1);"),
                "status 默认值分支应保留");

        GeneratedFile controller = fileEndingWith(files, "OrderInfoController.java");
        assertTrue(controller.getContent().contains("R<PageResult<OrderInfoDTO>> list("));
        assertTrue(controller.getContent().contains("@SaCheckPermission(\"order-info:list\")"),
                "后端控制器应声明 @SaCheckPermission(\"order-info:list\")");
        assertFalse(controller.getContent().contains("IPage"));

        GeneratedFile converter = fileEndingWith(files, "OrderInfoConvertMapper.java");
        assertTrue(converter.getContent().contains("@Mapper(config = BaseMapperConfig.class)"),
                "生成转换器必须引用统一 MapStruct 配置");
        String mapperConfigSource = Files.readString(Path.of(
                "src/main/java/io/github/kevin/codify/converter/BaseMapperConfig.java"),
                StandardCharsets.UTF_8);
        assertTrue(mapperConfigSource.contains("componentModel = \"spring\""));
        assertTrue(mapperConfigSource.contains("unmappedTargetPolicy = ReportingPolicy.ERROR"));
        assertTrue(mapperConfigSource.contains("unmappedSourcePolicy = ReportingPolicy.IGNORE"));

        GeneratedFile sql = fileEndingWith(files, "order-info_menu_permission.sql");
        assertTrue(sql.getContent().contains("INSERT INTO permission"));
        assertTrue(sql.getContent().contains("order-info:list"));

        GeneratedFile api = fileEndingWith(files, "order-info.ts");
        assertTrue(api.getContent().contains("pageOrderInfos"));
        assertTrue(api.getContent().contains("PageResult<OrderInfoDTO>"));
        assertTrue(api.getContent().contains("`/order-infos/${id}`"));
        assertFalse(api.getContent().contains("$\\{"));

        GeneratedFile index = fileEndingWith(files, "index.vue");
        assertTrue(index.getContent().contains("`共 ${itemCount} 条`"));
        assertTrue(index.getContent().contains("`确定删除「${row.id}」吗？`"));
        assertTrue(index.getContent().contains("remote"), "列表应启用服务端分页");
        assertFalse(index.getContent().contains("$\\{"));
    }

    @Test
    void generatedConverterUsesSharedStrictMapperConfig() throws IOException {
        CodeGenerator generator = new CodeGenerator(buildFreemarkerConfig());
        List<GeneratedFile> files = generator.generate(buildOrderTable(), new GenerateOptions(), baseDir);

        GeneratedFile converter = fileEndingWith(files, "OrderInfoConvertMapper.java");
        assertTrue(converter.getContent().contains("import io.github.kevin.codify.converter.BaseMapperConfig;"),
                "生成转换器必须引用通用 converter 包的共享配置");
        assertTrue(converter.getContent().contains("@Mapper(config = BaseMapperConfig.class)"),
                "生成转换器必须接入统一 MapStruct 配置");

        String mapperConfigSource = Files.readString(Path.of(
                "src/main/java/io/github/kevin/codify/converter/BaseMapperConfig.java"),
                StandardCharsets.UTF_8);
        assertTrue(mapperConfigSource.contains("componentModel = \"spring\""));
        assertTrue(mapperConfigSource.contains("unmappedTargetPolicy = ReportingPolicy.ERROR"));
        assertTrue(mapperConfigSource.contains("unmappedSourcePolicy = ReportingPolicy.IGNORE"));
    }

    @Test
    void generatedDtoSourcesUseLayeredPackagesAndImports() throws IOException {
        CodeGenerator generator = new CodeGenerator(buildFreemarkerConfig());
        List<GeneratedFile> files = generator.generate(buildOrderTable(), new GenerateOptions(), baseDir);

        assertThat(fileEndingWith(files, "OrderInfoDTO.java").getContent())
                .contains("package io.github.kevin.codify.web.dto.resp;");
        assertThat(fileEndingWith(files, "OrderInfoCreateRequest.java").getContent())
                .contains("package io.github.kevin.codify.web.dto.req;");
        assertThat(fileEndingWith(files, "OrderInfoUpdateRequest.java").getContent())
                .contains("package io.github.kevin.codify.web.dto.req;");

        for (String suffix : List.of("OrderInfoController.java", "OrderInfoService.java",
                "OrderInfoServiceImpl.java", "OrderInfoConvertMapper.java")) {
            assertThat(fileEndingWith(files, suffix).getContent())
                    .as("生成物必须显式引用 req/resp 分层 DTO：%s", suffix)
                    .contains("import io.github.kevin.codify.web.dto.req.OrderInfoCreateRequest;")
                    .contains("import io.github.kevin.codify.web.dto.req.OrderInfoUpdateRequest;")
                    .contains("import io.github.kevin.codify.web.dto.resp.OrderInfoDTO;");
        }
    }

    @Test
    void templates_useOnlyFreeMarkerAndContainNoSqlMapperAnnotations() throws IOException {
        Path templateDir = Path.of("src/main/resources/templates/codegen");
        Set<String> actualNames;
        try (var paths = Files.list(templateDir)) {
            actualNames = paths.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .collect(Collectors.toSet());
        }
        assertThat(actualNames)
                .as("模板目录必须恰好包含规则声明的 13 个模板")
                .containsExactlyInAnyOrderElementsOf(TEMPLATE_NAMES);
        assertThat(actualNames).allSatisfy(name ->
                assertThat(name).matches(".*\\.(java|vue|ts|sql)\\.ftl"));

        for (String templateName : TEMPLATE_NAMES) {
            try (InputStream input = CodeGenerator.class.getResourceAsStream(
                    "/templates/codegen/" + templateName)) {
                assertNotNull(input, "缺少模板: " + templateName);
                String source = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                assertFalse(source.contains("<th:") || source.contains("</th:"),
                        templateName + " 不得包含 Thymeleaf 指令");
                assertFalse(source.matches("(?s).*@(Select|Insert|Update|Delete)\\s*\\(.*"),
                        templateName + " 不得包含 MyBatis SQL 注解");
                assertFalse(source.contains("$\\{"), templateName + " 不得使用错误的 JS 转义");
            }
        }
    }

    @Test
    void generate_preservesExistingFilesUnlessOverwriteIsEnabled() throws IOException {
        CodeGenerator generator = new CodeGenerator(buildFreemarkerConfig());
        List<GeneratedFile> first = generator.generate(buildOrderTable(), new GenerateOptions(), baseDir);
        Map<String, String> originalContents = new HashMap<>();
        for (GeneratedFile file : first) {
            originalContents.put(file.getRelativePath(),
                    Files.readString(baseDir.resolve(file.getRelativePath()), StandardCharsets.UTF_8));
        }

        for (GeneratedFile file : first) {
            Files.writeString(baseDir.resolve(file.getRelativePath()),
                    "手工修改：" + file.getRelativePath(), StandardCharsets.UTF_8);
        }

        List<GeneratedFile> skipped = generator.generate(buildOrderTable(), new GenerateOptions(), baseDir);
        assertThat(skipped).hasSize(TEMPLATE_NAMES.size())
                .allSatisfy(file -> assertThat(file.isSkipped()).isTrue());
        for (GeneratedFile file : skipped) {
            assertThat(Files.readString(baseDir.resolve(file.getRelativePath()), StandardCharsets.UTF_8))
                    .as("overwrite=false 不得覆盖人工修改：%s", file.getRelativePath())
                    .isEqualTo("手工修改：" + file.getRelativePath());
        }

        GenerateOptions overwrite = new GenerateOptions();
        overwrite.setOverwrite(true);
        List<GeneratedFile> replaced = generator.generate(buildOrderTable(), overwrite, baseDir);
        assertThat(replaced).hasSize(TEMPLATE_NAMES.size())
                .allSatisfy(file -> assertThat(file.isSkipped()).isFalse());
        for (GeneratedFile file : replaced) {
            assertThat(Files.readString(baseDir.resolve(file.getRelativePath()), StandardCharsets.UTF_8))
                    .as("overwrite=true 应重新生成：%s", file.getRelativePath())
                    .isEqualTo(originalContents.get(file.getRelativePath()));
        }
    }

    private static GeneratedFile fileEndingWith(List<GeneratedFile> files, String suffix) {
        return files.stream()
                .filter(f -> f.getRelativePath().endsWith(suffix))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少生成文件: " + suffix));
    }

    /** 构造一张带审计字段、自增主键、字符串、BigDecimal 与 status 的订单表。 */
    private static TableMeta buildOrderTable() {
        TableMeta meta = new TableMeta();
        meta.setTableName("t_order_info");
        meta.setTableComment("订单");
        meta.setPkgSegment("orderinfo");
        meta.setHasAudit(true);

        List<ColumnMeta> columns = new ArrayList<>();
        ColumnMeta id = column("id", "id", "Long", "主键", true, true, false, false);
        columns.add(id);
        columns.add(column("order_no", "orderNo", "String", "订单号", false, false, false, false));
        columns.add(column("amount", "amount", "BigDecimal", "金额", false, true, false, false));
        columns.add(column("status", "status", "Integer", "状态", false, true, false, false));
        columns.add(column("created_at", "createdAt", "LocalDateTime", "创建时间",
                false, true, false, true));
        columns.add(column("updated_at", "updatedAt", "LocalDateTime", "更新时间",
                false, true, false, true));

        meta.setColumns(columns);
        meta.setPrimaryKey(id);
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
}
