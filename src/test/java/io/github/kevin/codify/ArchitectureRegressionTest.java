package io.github.kevin.codify;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kevin.codify.codegen.controller.CodeGenController;
import io.github.kevin.codify.codegen.model.GenerateOptions;
import io.github.kevin.codify.codegen.service.CodeGenerator;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.GlobalExceptionHandler;
import io.github.kevin.codify.common.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("架构回归：响应契约、SQL 与代码生成模板")
class ArchitectureRegressionTest {

    @Test
    @DisplayName("兜底异常不回传内部原文")
    void globalHandlerNeverEchoesExceptionMessage() {
        var response = new GlobalExceptionHandler()
                .handleOther(new IllegalStateException("SELECT * FROM secret_table at /app/config"));
        assertThat(response.getCode()).isEqualTo(ApiCode.INTERNAL);
        assertThat(response.getMessage()).isEqualTo("系统繁忙，请稍后再试");
        assertThat(response.getMessage()).doesNotContain("SELECT", "secret", "/app");
    }

    @Test
    @DisplayName("PageResult 保持前端分页字段契约")
    void pageResultKeepsFrontendContract() throws Exception {
        var mybatisPage = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<String>(2, 10, 21);
        mybatisPage.setRecords(new ArrayList<>(List.of("a")));
        PageResult<String> page = PageResult.of(mybatisPage);
        JsonMapper mapper = JsonMapper.builder().build();
        var json = mapper.readTree(mapper.writeValueAsString(page));
        assertThat(json.get("records").size()).isEqualTo(1);
        assertThat(json.get("total").asLong()).isEqualTo(21);
        assertThat(json.get("current").asLong()).isEqualTo(2);
        assertThat(json.get("size").asLong()).isEqualTo(10);
        assertThat(json.get("pages").asLong()).isEqualTo(3);
    }

    @Test
    @DisplayName("Mapper XML 全部可解析且禁止字符串拼接参数")
    void mapperXmlIsParseableAndUsesBoundParameters() throws IOException {
        Path dir = Path.of("src/main/resources/mapper");
        List<Path> xmlFiles;
        try (Stream<Path> paths = Files.walk(dir)) {
            xmlFiles = paths.filter(path -> path.toString().endsWith(".xml")).toList();
        }
        assertThat(xmlFiles).isNotEmpty();
        for (Path xml : xmlFiles) {
            Configuration configuration = new Configuration();
            configuration.setMapUnderscoreToCamelCase(true);
            try (InputStream in = Files.newInputStream(xml)) {
                new XMLMapperBuilder(in, configuration, xml.getFileName().toString(),
                        configuration.getSqlFragments()).parse();
            }
            assertThat(Files.readString(xml))
                    .as("XML SQL 参数必须预编译：%s", xml)
                    .doesNotContain("${");
        }
    }

    @Test
    @DisplayName("固定限量查询全部使用 XML 绑定参数并保留过滤、排序与投影")
    void fixedLimitQueriesKeepTheirSqlShape() throws IOException {
        LocalDateTime cutoff = LocalDateTime.of(2026, 11, 20, 10, 0);
        List<BoundQueryExpectation> queries = List.of(
                boundQuery("CodeSnapshotMapper", "selectPending", Map.of(
                                "archiveStatus", "PENDING", "types", List.of("MANUAL", "SUBMIT"), "limit", 20),
                        "FROM code_snapshot", "archive_status = ?", "type IN ( ? , ? )"),
                boundQuery("WorkspaceMapper", "selectActive", Map.of("activeAfter", cutoff, "limit", 50),
                        "FROM ws_workspace", "last_active_at > ?", "ORDER BY last_active_at DESC"),
                boundQuery("BrowserErrorMapper", "selectRecent", Map.of(
                                "workspaceId", 7L, "capturedAfter", cutoff, "limit", 200),
                        "FROM browser_error", "workspace_id = ?", "captured_at >= ?",
                        "ORDER BY captured_at DESC"),
                boundQuery("CodeSubmissionMapper", "selectLatest", Map.of("workspaceId", 7L, "limit", 1),
                        "FROM code_submission", "workspace_id = ?", "ORDER BY submitted_at DESC"),
                boundQuery("PracticeSessionMapper", "selectLatestByUserHostAndStatus", Map.of(
                                "userId", 3L, "hostId", 5L, "status", "ONGOING", "limit", 1),
                        "user_id = ?", "host_id = ?", "status = ?", "ORDER BY id DESC"),
                boundQuery("PracticeSessionMapper", "selectLatestActiveByUserHost", Map.of(
                                "userId", 3L, "hostId", 5L, "statuses", List.of("ONGOING", "IN_PROGRESS"),
                                "createdAfter", cutoff, "limit", 1),
                        "user_id = ?", "host_id = ?", "status IN ( ? , ? )", "created_at >= ?",
                        "ORDER BY id DESC"),
                boundQuery("PracticeSessionMapper", "selectLatestRecentByUserHost", Map.of(
                                "userId", 3L, "hostId", 5L, "createdAfter", cutoff, "limit", 1),
                        "user_id = ?", "host_id = ?", "created_at >= ?", "ORDER BY id DESC"),
                boundQuery("ExamSessionMapper", "selectByExamAndUser", Map.of(
                                "examId", 11L, "userId", 3L, "limit", 1),
                        "exam_id = ?", "user_id = ?"),
                boundQuery("ExamSessionMapper", "selectActiveByUser", Map.of(
                                "userId", 3L, "status", "ENTERED", "deadlineAfter", cutoff, "limit", 1),
                        "user_id = ?", "status = ?", "deadline > ?", "ORDER BY id DESC"),
                boundQuery("ExamRecordMapper", "selectLatestInProgress", Map.of(
                                "userId", 3L, "questionId", 13L, "hostId", 5L,
                                "status", "IN_PROGRESS", "limit", 1),
                        "question_id = ?", "user_id = ?", "host_id = ?", "status = ?", "ORDER BY id DESC"),
                boundQuery("ExamRecordMapper", "rankTop", Map.of("limit", 5),
                        "FROM exam_record", "GROUP BY r.user_id", "ORDER BY totalScore DESC"),
                boundQuery("DashboardMapper", "selectStudentRecentSubmissions", Map.of("userId", 3L, "limit", 5),
                        "FROM code_submission", "student_id = ?", "ORDER BY s.submitted_at DESC"),
                boundQuery("DashboardMapper", "selectStudentRecentHelp", Map.of("userId", 3L, "limit", 5),
                        "FROM help_request", "student_id = ?", "ORDER BY hr.created_at DESC"),
                boundQuery("DashboardMapper", "selectTeacherRecentHelp", Map.of("userId", 3L, "limit", 5),
                        "FROM help_request", "tc.user_id = ?", "ORDER BY hr.created_at DESC"),
                boundQuery("DashboardMapper", "selectTeacherRecentSubmissions", Map.of("userId", 3L, "limit", 8),
                        "FROM code_submission", "tc.user_id = ?", "ORDER BY s.submitted_at DESC"),
                boundQuery("UserMapper", "selectIdsByOrgAndKeyword", Map.of(
                                "orgId", 17L, "keyword", "ali", "limit", 5000),
                        "FROM `user`", "org_id = ?", "username LIKE CONCAT('%', ?, '%')",
                        "nickname LIKE CONCAT('%', ?, '%')"));

        Map<String, Configuration> configurations = new HashMap<>();
        for (BoundQueryExpectation query : queries) {
            Configuration configuration = configurations.computeIfAbsent(query.mapper(), ignored -> {
                try {
                    return parseMapper(query.mapper());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            var boundSql = configuration.getMappedStatement(
                    "io.github.kevin.codify.mapper." + query.mapper() + "." + query.statement())
                    .getBoundSql(query.parameters());
            String sql = boundSql.getSql().replaceAll("\\s+", " ").trim();
            assertThat(sql).as(query.mapper() + "." + query.statement()).contains(query.sqlFragments());
            assertThat(sql).contains("LIMIT ?").doesNotContain("${");
            assertThat(boundSql.getParameterMappings()).isNotEmpty();
            assertThat(boundSql.getParameterMappings().getLast().getProperty()).isEqualTo("limit");
        }

        Configuration userConfiguration = parseMapper("UserMapper");
        String namespace = "io.github.kevin.codify.mapper.UserMapper.selectIdsByOrgAndKeyword";
        Map<String, Object> orgOnly = new HashMap<>();
        orgOnly.put("orgId", 17L);
        orgOnly.put("keyword", null);
        orgOnly.put("limit", 5000);
        String orgSql = userConfiguration.getMappedStatement(namespace).getBoundSql(orgOnly).getSql();
        assertThat(orgSql).contains("org_id = ?").doesNotContain("LIKE");

        Map<String, Object> keywordOnly = new HashMap<>();
        keywordOnly.put("orgId", null);
        keywordOnly.put("keyword", "ali");
        keywordOnly.put("limit", 5000);
        String keywordSql = userConfiguration.getMappedStatement(namespace).getBoundSql(keywordOnly).getSql();
        assertThat(keywordSql).contains("username LIKE").doesNotContain("org_id = ?");

        Configuration recordConfiguration = parseMapper("ExamRecordMapper");
        String recordSql = recordConfiguration.getMappedStatement(
                        "io.github.kevin.codify.mapper.ExamRecordMapper.selectLatestInProgress")
                .getBoundSql(queries.stream().filter(q -> q.statement().equals("selectLatestInProgress"))
                        .findFirst().orElseThrow().parameters()).getSql();
        assertThat(recordSql).doesNotContain("transcript", "submit_screenshot", "submit_output");
    }

    @Test
    @DisplayName("统计聚合、下钻与看板限量查询留在 SQL，并默认拒绝未知范围")
    void aggregationQueriesStayInSqlAndFailClosed() throws IOException {
        Configuration statistics = parseMapper("ExamStatisticsMapper");
        String namespace = "io.github.kevin.codify.mapper.ExamStatisticsMapper.";
        Map<String, Object> userScope = Map.of("scope", "USER", "scopeUserId", 3L);
        for (String statement : List.of("countTotal", "groupByOrg", "groupByChapter", "groupByStatus")) {
            String sql = statistics.getMappedStatement(namespace + statement).getBoundSql(userScope).getSql();
            assertThat(sql).contains("COUNT(*)", "er.user_id = ?", "er.status <> 'REVOKED'")
                    .doesNotContain("${");
        }
        assertThat(statistics.getMappedStatement(namespace + "groupByOrg").getBoundSql(userScope).getSql())
                .contains("GROUP BY");
        assertThat(statistics.getMappedStatement(namespace + "groupByChapter").getBoundSql(userScope).getSql())
                .contains("GROUP BY");
        assertThat(statistics.getMappedStatement(namespace + "groupByStatus").getBoundSql(userScope).getSql())
                .contains("GROUP BY er.status");

        Map<String, Object> invalidScope = Map.of("scope", "UNKNOWN");
        assertThat(statistics.getMappedStatement(namespace + "countTotal").getBoundSql(invalidScope).getSql())
                .contains("AND 1 = 0");

        Map<String, Object> drillDown = new HashMap<>();
        drillDown.put("scope", "ORG");
        drillDown.put("scopeOrgId", 17L);
        drillDown.put("dimension", "org");
        drillDown.put("groupId", 9L);
        drillDown.put("status", null);
        drillDown.put("nullStatus", false);
        String detail = statistics.getMappedStatement(namespace + "selectDetail").getBoundSql(drillDown).getSql();
        assertThat(detail).contains("EXISTS", "grouped_user.org_id = ?", "u.org_id = ?")
                .doesNotContain("IN (", "${");
        drillDown = new HashMap<>();
        drillDown.put("scope", "ALL");
        drillDown.put("dimension", "invalid");
        drillDown.put("groupId", 9L);
        drillDown.put("status", null);
        drillDown.put("nullStatus", false);
        assertThat(statistics.getMappedStatement(namespace + "selectDetail").getBoundSql(drillDown).getSql())
                .contains("AND 1 = 0");

        Configuration dashboard = parseMapper("DashboardMapper");
        String statusSql = dashboard.getMappedStatement(
                        "io.github.kevin.codify.mapper.DashboardMapper.selectTeacherHelpStatus")
                .getBoundSql(Map.of("userId", 3L)).getSql();
        assertThat(statusSql).contains("COUNT(*)", "GROUP BY hr.status", "tc.user_id = ?");

        String userGroupSql = parseMapper("UserMapper").getMappedStatement(
                        "io.github.kevin.codify.mapper.UserMapper.countByOrganization")
                .getBoundSql(Map.of()).getSql();
        assertThat(userGroupSql).contains("COUNT(*)", "GROUP BY org_id");
    }

    @Test
    @DisplayName("Service 不得用 JDBC 或内存截断实现统计聚合与限量查询")
    void servicesDoNotAggregateRowsOrTruncateQueriesInMemory() throws IOException {
        Path serviceDir = Path.of("src/main/java/io/github/kevin/codify/service");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(serviceDir)) {
            for (Path path : paths.filter(item -> item.toString().endsWith(".java")).toList()) {
                String source = stripComments(Files.readString(path));
                if (source.contains("JdbcTemplate") || source.contains("selectList(null)")
                        || source.contains(".stream().limit(")) {
                    violations.add(path.toString());
                }
            }
        }
        assertThat(violations).as("统计与限量语义必须下沉到 Mapper SQL").isEmpty();
    }

    @Test
    @DisplayName("多考试会话查询使用绑定参数且不截断为单条")
    void activeExamListQueryKeepsAllSessionsWithBoundParameters() throws IOException {
        Configuration configuration = parseMapper("ExamSessionMapper");
        Map<String, Object> parameters = Map.of(
                "userId", 3L, "status", "ENTERED", "deadlineAfter", LocalDateTime.now());
        var boundSql = configuration.getMappedStatement(
                        "io.github.kevin.codify.mapper.ExamSessionMapper.selectActiveListByUser")
                .getBoundSql(parameters);
        String sql = boundSql.getSql().replaceAll("\\s+", " ").trim();

        assertThat(sql).contains("FROM exam_session", "user_id = ?", "status = ?",
                "deadline > ?", "ORDER BY id DESC").doesNotContain("LIMIT", "${");
        assertThat(boundSql.getParameterMappings()).extracting(mapping -> mapping.getProperty())
                .containsExactly("userId", "status", "deadlineAfter");
    }

    @Test
    @DisplayName("增量迁移补齐题目名称并幂等注册作业管理菜单")
    void incrementalMigrationsRepairQuestionNameAndRegisterAssignmentMenu() throws IOException {
        String questionMigration = Files.readString(
                Path.of("src/main/resources/db/migration/V12__exam_question_name.sql"));
        assertThat(questionMigration)
                .contains("ALTER TABLE `exam_question`", "ADD COLUMN `name` VARCHAR(256) NULL",
                        "AFTER `title`")
                .doesNotContain("DROP COLUMN");

        String menuMigration = Files.readString(
                Path.of("src/main/resources/db/migration/V13__assignment_manage_menu.sql"));
        assertThat(menuMigration)
                .contains("'/assignments/manage'", "'codify/assignment/manage/index'",
                        "'edu:assignment:list'", "CONCAT('menu:', menu.id)", "NOT EXISTS")
                .doesNotContain("DELETE FROM", "DROP TABLE");
    }

    @Test
    @DisplayName("课程活动迁移合并菜单并固定远程升级顺序")
    void courseActivityMigrationKeepsMenuStructureAndOrder() throws IOException {
        String migration = Files.readString(
                Path.of("src/main/resources/db/migration/V15__course_activity_menu.sql"));

        assertThat(migration)
                .contains("'课程活动'", "'lucide:calendar-check'", "'/chapters'",
                        "'/assignments/manage'", "'/exam/questions'", "'/exam/list'",
                        "'/my-exam'", "'/exam/records'", "'/exam/statistics'",
                        "'/exam/manage'", "'/exam/files'", "WHEN '/my-exam' THEN 40",
                        "sort = 4, status = 1", "sort = 3, status = 1",
                        "LEFT JOIN sys_menu child", "child.id IS NULL")
                .doesNotContain("DROP TABLE");
        assertThat(Files.readString(Path.of("SQL/18_course_activity_menu.sql")))
                .isEqualTo(migration);
    }

    @Test
    @DisplayName("P2 迁移与远程升级脚本保持逐版本一致")
    void p2MigrationsKeepRemoteUpgradeOrder() throws IOException {
        Map<String, String> mirrors = Map.of(
                "V17__exam_session_expiry_index.sql", "17_exam_session_expiry_index.sql",
                "V18__message_permissions.sql", "18_message_permissions.sql",
                "V19__query_governance_indexes.sql", "20_query_governance_indexes.sql");
        for (var entry : mirrors.entrySet()) {
            String flyway = Files.readString(
                    Path.of("src/main/resources/db/migration", entry.getKey()));
            assertThat(Files.readString(Path.of("SQL", entry.getValue())))
                    .as(entry.getKey()).isEqualTo(flyway);
        }
        String indexes = Files.readString(
                Path.of("src/main/resources/db/migration/V19__query_governance_indexes.sql"));
        assertThat(indexes).contains("idx_sub_workspace_time", "idx_cs_retention",
                "idx_cs_pending", "idx_msg_unread").doesNotContain("DROP TABLE", "DROP INDEX");
    }

    @Test
    @DisplayName("课程案例模板迁移建表幂等且只授权教师与超管")
    void courseTemplateMigrationCreatesTablesAndTeacherOnlyGrants() throws IOException {
        String migration = Files.readString(
                Path.of("src/main/resources/db/migration/V20__course_case_template.sql"));

        assertThat(migration)
                .contains("CREATE TABLE IF NOT EXISTS `edu_course_template`",
                        "CREATE TABLE IF NOT EXISTS `edu_course_template_file`",
                        "UNIQUE KEY `uk_course_template_course` (`course_id`)",
                        "UNIQUE KEY `uk_course_template_file_path` (`template_id`, `file_path`)",
                        "ON DELETE CASCADE",
                        "'/course-templates'", "'codify/course_template/index'",
                        "'edu:course-template:list'", "'edu:course-template:add'",
                        "'edu:course-template:update'", "'edu:course-template:delete'",
                        "managed_role.code IN ('super-admin', 'teacher')")
                .doesNotContain("DROP TABLE", "DELETE FROM");
        assertThat(Files.readString(Path.of("SQL/21_course_case_template.sql")))
                .isEqualTo(migration);
    }

    @Test
    @DisplayName("启动种子不重复创建已迁空的旧菜单模块")
    void startupSeedDoesNotRecreateLegacyActivityModules() throws IOException {
        String initializer = Files.readString(
                Path.of("src/main/java/io/github/kevin/codify/startup/DataInitializer.java"));

        assertThat(initializer)
                .doesNotContain("module_name = '考试管理'", "ensureModule(\"章节管理\"",
                        "ensureModule(\"作业管理\"", "ensureModule(\"上机考试\"");
    }

    private static BoundQueryExpectation boundQuery(String mapper, String statement,
                                                     Map<String, Object> parameters,
                                                     String... sqlFragments) {
        return new BoundQueryExpectation(mapper, statement, parameters, List.of(sqlFragments));
    }

    private static Configuration parseMapper(String mapperName) throws IOException {
        Configuration configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        Path xml = Path.of("src/main/resources/mapper", mapperName + ".xml");
        try (InputStream in = Files.newInputStream(xml)) {
            new XMLMapperBuilder(in, configuration, xml.getFileName().toString(),
                    configuration.getSqlFragments()).parse();
        }
        return configuration;
    }

    private record BoundQueryExpectation(String mapper, String statement,
                                         Map<String, Object> parameters, List<String> sqlFragments) {
    }

    @Test
    @DisplayName("排行榜不再全表读取用户后在内存关联")
    void rankAggregationDoesNotScanWholeUserTable() throws IOException {
        String service = stripComments(Files.readString(Path.of(
                "src/main/java/io/github/kevin/codify/service/impl/PracticeServiceImpl.java")));
        assertThat(service).doesNotContain("userMapper.selectList(null)", "userMapper.selectById(");
        Configuration configuration = parseMapper("ExamRecordMapper");
        var boundSql = configuration.getMappedStatement(
                        "io.github.kevin.codify.mapper.ExamRecordMapper.rankList")
                .getBoundSql(null);
        assertThat(boundSql.getSql().replaceAll("\\s+", " ")).contains(
                "DENSE_RANK()", "JOIN `user`", "GROUP BY").doesNotContain("${");
    }

    @Test
    @DisplayName("代码生成模板禁止持久层公共 API、SQL 注解与错误引擎语法")
    void codegenTemplatesNeverEmitForbiddenPatterns() throws IOException {
        Path dir = Path.of("src/main/resources/templates/codegen");
        assertThat(filesContaining(dir, ".ftl", "th:block", "th:if", "th:each", "th:utext",
                "th:unless", "th:text", "@Select(", "@Update(", "@Insert(", "@Delete(",
                "$\\{")).isEmpty();
        for (String publicTemplate : List.of("service.java.ftl", "controller.java.ftl", "api.ts.ftl")) {
            assertThat(Files.readString(dir.resolve(publicTemplate)))
                    .as("公共 API 模板不得暴露分页与查询持久层类型：%s", publicTemplate)
                    .doesNotContain("IPage<", "LambdaQueryWrapper");
        }
        assertThat(filesContaining(dir, ".ftl", "PageResult<")).isNotEmpty();
        assertThat(Files.readString(dir.resolve("convertMapper.java.ftl")))
                .contains("BaseMapperConfig.class");
    }

    @Test
    @DisplayName("DTO 源码不得留在 web.dto 根包")
    void dtoSourcesDoNotRemainInRootPackage() throws IOException {
        Path dtoRoot = Path.of("src/main/java/io/github/kevin/codify/web/dto");
        List<Path> rootDtos;
        try (Stream<Path> paths = Files.list(dtoRoot)) {
            rootDtos = paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .toList();
        }
        assertThat(rootDtos).as("独立 DTO 必须迁入 req、resp 或 query 子包").isEmpty();
    }

    @Test
    @DisplayName("代码生成模板只引用 req/resp DTO 分层包")
    void codegenTemplatesUseLayeredDtoPackages() throws IOException {
        Path dir = Path.of("src/main/resources/templates/codegen");
        Map<String, String> dtoPackages = Map.of(
                "dto.java.ftl", "${names.rootPackage}.web.dto.resp",
                "createRequest.java.ftl", "${names.rootPackage}.web.dto.req",
                "updateRequest.java.ftl", "${names.rootPackage}.web.dto.req");
        for (Map.Entry<String, String> dtoPackage : dtoPackages.entrySet()) {
            assertThat(Files.readString(dir.resolve(dtoPackage.getKey())))
                    .as("DTO 模板必须声明分层包：%s", dtoPackage.getKey())
                    .contains("package " + dtoPackage.getValue() + ";");
        }

        for (String template : List.of("controller.java.ftl", "service.java.ftl",
                "serviceImpl.java.ftl", "convertMapper.java.ftl")) {
            String source = Files.readString(dir.resolve(template));
            assertThat(source).as("生成物必须显式导入 req/resp DTO：%s", template)
                    .contains("import io.github.kevin.codify.web.dto.req.")
                    .contains("import io.github.kevin.codify.web.dto.resp.");
        }

        Pattern rootDtoReference = Pattern.compile(
                "(?m)^(?:package|import)\\s+[^;]*\\.web\\.dto(?:\\.[A-Z]\\w*)?;");
        List<String> misplaced = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.filter(item -> item.toString().endsWith(".ftl")).toList()) {
                if (rootDtoReference.matcher(Files.readString(path)).find()) {
                    misplaced.add(path.toString());
                }
            }
        }
        assertThat(misplaced).as("模板不得 import 或声明 web.dto 根包模型").isEmpty();
    }

    @Test
    @DisplayName("代码生成请求 options 同时要求非空与级联校验")
    void codegenRequestOptionsAreNonNullAndCascaded() throws NoSuchFieldException {
        Field options = CodeGenController.GenerateRequest.class.getDeclaredField("options");

        assertThat(options.getType()).isEqualTo(GenerateOptions.class);
        assertThat(options.getAnnotation(NotNull.class)).as("options 必须保留 @NotNull 字节码元数据").isNotNull();
        assertThat(options.getAnnotation(Valid.class)).as("options 必须保留 @Valid 字节码元数据").isNotNull();
    }

    @Test
    @DisplayName("权限 SQL 模板使用转义器、事务与幂等插入")
    void permissionSqlTemplateUsesEscapersAndIdempotentTransactions() throws IOException {
        String template = codegenTemplate("menu_permission.sql.ftl");

        assertThat(template)
                .contains("${esc.sqlString(names.menuName)}", "${esc.lineComment(names.menuName)}",
                        "START TRANSACTION;", "COMMIT;", "WHERE NOT EXISTS")
                .doesNotContain("LAST_INSERT_ID");
    }

    @Test
    @DisplayName("Java/Vue/SQL 模板对用户可控字符串按上下文转义")
    void codegenTemplatesEscapeUserControlledStringsByContext() throws IOException {
        for (String templateName : List.of("controller.java.ftl", "serviceImpl.java.ftl",
                "index.vue.ftl", "formModal.vue.ftl", "api.ts.ftl", "menu_permission.sql.ftl")) {
            String template = codegenTemplate(templateName);
            assertThat(template).as("菜单名不得绕过转义器：%s", templateName)
                    .doesNotContain("${names.menuName}");
            assertThat(template).as("字段注释不得绕过转义器：%s", templateName)
                    .doesNotContain("${col.comment");
        }

        assertThat(codegenTemplate("controller.java.ftl"))
                .contains("value = \"新增${esc.javaString(names.menuName)}\"",
                        "menuName = \"${esc.javaString(names.menuName)}\"");
        assertThat(codegenTemplate("serviceImpl.java.ftl"))
                .contains("return \"${esc.javaString(names.menuName)}\";");
        assertThat(codegenTemplate("index.vue.ftl"))
                .contains("title: '${esc.jsString(col.comment!col.javaName)}'",
                        "新增${esc.htmlText(names.menuName)}");
        assertThat(codegenTemplate("formModal.vue.ftl"))
                .contains("label=\"${esc.htmlText(col.comment!col.javaName)}\"",
                        "message: '请输入${esc.jsString(col.comment!col.javaName)}'",
                        "编辑${esc.jsString(names.menuName)}");
        assertThat(codegenTemplate("menu_permission.sql.ftl"))
                .contains("${esc.sqlString(names.menuName)}", "${esc.lineComment(names.menuName)}");
    }

    private static String codegenTemplate(String templateName) throws IOException {
        try (InputStream input = CodeGenerator.class.getResourceAsStream("/templates/codegen/" + templateName)) {
            assertThat(input).as("classpath 缺少代码生成模板：%s", templateName).isNotNull();
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String stripComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)^\\s*//.*$", " ");
    }

    private static List<String> filesContaining(Path dir, String suffix, String... needles) throws IOException {
        List<String> matches = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.filter(item -> item.toString().endsWith(suffix)).toList()) {
                String source = Files.readString(path);
                for (String needle : needles) {
                    if (source.contains(needle)) {
                        matches.add(path + " 包含 " + needle);
                    }
                }
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return matches;
    }
}
