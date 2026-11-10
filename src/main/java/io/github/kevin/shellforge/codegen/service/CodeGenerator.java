package io.github.kevin.shellforge.codegen.service;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import io.github.kevin.shellforge.codegen.exception.CodegenException;
import io.github.kevin.shellforge.codegen.model.GeneratedFile.FileType;
import io.github.kevin.shellforge.codegen.model.GenerateOptions;
import io.github.kevin.shellforge.codegen.model.GeneratedFile;
import io.github.kevin.shellforge.codegen.model.TableMeta;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.exceptions.TemplateProcessingException;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * 代码渲染核心（纯内存输入，不依赖数据库）。
 *
 * <p>职责：依据 {@link TableMeta} + {@link GenerateOptions} 推导命名上下文、调用双模板引擎渲染、
 * 计算落盘相对路径并写盘，最终返回 {@link GeneratedFile} 清单。
 * 模板文件位于 classpath {@code /templates/codegen/}（由 {@code CodegenTemplateConfig} 配置）。
 *
 * <p>本类仅完成「骨架 + 上下文构造 + 路径计算 + 写盘逻辑」；模板渲染细节在 T03/T04 落地的
 * 13 个模板文件中实现（模板未就绪时 {@code engine.process} 会抛模板缺失异常，属预期）。
 */
@Service
@RequiredArgsConstructor
public class CodeGenerator {

    /** 后端 Java 模板引擎（Thymeleaf，TEXT 模式）。 */
    private final SpringTemplateEngine thymeleafEngine;

    /** 前端 Vue / SQL 模板引擎（Freemarker）。 */
    private final Configuration freemarkerConfig;

    /** 生成物固定基包（与 {@link TableMeta#getPackageBase()} 一致）。 */
    private static final String PACKAGE_BASE = "io.github.kevin.shellforge.generated";

    /**
     * 渲染并写盘。
     *
     * @param meta     表元数据（内存对象，不查库）
     * @param opts     生成选项
     * @param baseDir  写盘基址（由配置 {@code shellforge.codegen.output.base-dir} 解析，默认项目根）
     * @return 生成文件清单（含被跳过文件）
     */
    public List<GeneratedFile> generate(TableMeta meta, GenerateOptions opts, Path baseDir) {
        Names names = resolveNames(meta, opts);

        // 统一模板上下文（架构「七、模板文件清单」）
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("meta", meta);
        ctx.put("opts", opts);
        ctx.put("names", names);
        ctx.put("cols", meta.getEditableColumns());
        ctx.put("pk", meta.getPrimaryKey());

        List<GeneratedFile> files = new ArrayList<>();
        String pkgSegment = names.getPkgSegment();
        String kebabName = names.getKebabName();

        // ===== 后端 Java（9 个 Thymeleaf 模板）=====
        if (opts.isGenBackend()) {
            String javaDir = "src/main/java/io/github/kevin/shellforge/generated/" + pkgSegment + "/";
            renderThymeleaf("entity.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + ".java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("mapper.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "Mapper.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("service.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "Service.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("serviceImpl.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "ServiceImpl.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("controller.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "Controller.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("dto.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "DTO.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("createRequest.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "CreateRequest.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("updateRequest.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "UpdateRequest.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
            renderThymeleaf("convertMapper.java", ctx,
                    baseDir.resolve(javaDir + names.getPascalName() + "ConvertMapper.java"), FileType.JAVA,
                    opts.isOverwrite(), baseDir, files);
        }

        // ===== 前端 Vue（2 个 Freemarker 模板）=====
        if (opts.isGenFrontend()) {
            String vueDir = "frontend/apps/web-naive/src/views/generated/" + kebabName + "/";
            renderFreemarker("index.vue.ftl", ctx,
                    baseDir.resolve(vueDir + "index.vue"), FileType.VUE,
                    opts.isOverwrite(), baseDir, files);
            renderFreemarker("formModal.vue.ftl", ctx,
                    baseDir.resolve(vueDir + names.getPascalName() + "FormModal.vue"), FileType.VUE,
                    opts.isOverwrite(), baseDir, files);
            renderFreemarker("api.ts.ftl", ctx,
                    baseDir.resolve("frontend/apps/web-naive/src/api/system/" + kebabName + ".ts"),
                    FileType.TS, opts.isOverwrite(), baseDir, files);
        }

        // ===== 权限 SQL（1 个 Freemarker 模板）=====
        if (opts.isGenSql()) {
            renderFreemarker("menu_permission.sql.ftl", ctx,
                    baseDir.resolve("src/main/resources/db/generated/" + names.getSqlFileName()),
                    FileType.SQL, opts.isOverwrite(), baseDir, files);
        }

        return files;
    }

    // ==================== 命名推导（架构「五、命名规则」）====================

    /**
     * 一次性推导全部命名（后端 / 前端 / SQL 三端共用同一 {@link Names} 对象，杜绝不一致）。
     *
     * <p>{@code moduleName}/{@code menuName}/{@code permissionPrefix} 等依赖表名推导的默认值
     * 在此按空值兜底填充（对齐架构「五」）。
     */
    Names resolveNames(TableMeta meta, GenerateOptions opts) {
        String raw = meta.getTableName();
        String stripped = stripPrefix(raw);                       // order_info
        String kebabName = stripped.replace("_", "-");            // order-info
        String pascalName = singularize(toPascalCase(kebabName)); // OrderInfo
        String camelName = decapitalize(pascalName);             // orderInfo
        String pkgSegment = stripped.replace("_", "");            // orderinfo
        String pluralKebab = kebabName + "s";                     // order-infos

        String menuName = opts.getMenuName();
        if (menuName == null || menuName.isBlank()) {
            menuName = (meta.getTableComment() != null && !meta.getTableComment().isBlank())
                    ? meta.getTableComment() : pascalName;
        }
        String moduleName = opts.getModuleName();
        if (moduleName == null || moduleName.isBlank()) {
            moduleName = menuName + "管理";
        }
        String permissionPrefix = opts.getPermissionPrefix();
        if (permissionPrefix == null || permissionPrefix.isBlank()) {
            permissionPrefix = kebabName;
        }

        return new Names(
                kebabName,
                pluralKebab,
                pascalName,
                camelName,
                pkgSegment,
                permissionPrefix,
                moduleName,
                menuName,
                "/system/" + kebabName,                 // menuPath
                "generated/" + kebabName + "/index",    // component
                "System" + pascalName,                  // defineOptionsName
                pluralKebab,                            // restResource
                pascalName,                             // apiFnPrefix
                kebabName + "_menu_permission.sql",     // sqlFileName
                PACKAGE_BASE + "." + pkgSegment         // packageName
        );
    }

    /** 去前缀（{@code t_}/{@code tbl_}）后转小写。 */
    private static String stripPrefix(String tableName) {
        String name = tableName.toLowerCase(Locale.ROOT);
        if (name.startsWith("tbl_")) {
            return name.substring(4);
        }
        if (name.startsWith("t_")) {
            return name.substring(2);
        }
        return name;
    }

    /** kebab-case → PascalCase（如 {@code order-info} → {@code OrderInfo}）。 */
    private static String toPascalCase(String kebab) {
        StringBuilder sb = new StringBuilder();
        for (String part : kebab.split("-")) {
            if (part.isEmpty()) {
                continue;
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    /** 首字母小写（PascalCase → camelCase）。 */
    private static String decapitalize(String name) {
        if (name.isEmpty()) {
            return name;
        }
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * 轻量单数化（仅规则化处理，不规则复数由开发者在选项 UI 手动修正）。
     * <ul>
     *   <li>{@code ies} → {@code y}（Categories → Category）</li>
     *   <li>{@code ses/xes/zes/ches/shes} → 去 {@code es}（Classes → Class）</li>
     *   <li>词尾 {@code s}（非 {@code ss}）→ 去 {@code s}（Orders → Order）</li>
     * </ul>
     */
    private static String singularize(String word) {
        if (word.length() > 3 && word.endsWith("ies")) {
            return word.substring(0, word.length() - 3) + "y";
        }
        if (word.length() > 3 && (word.endsWith("ses") || word.endsWith("xes")
                || word.endsWith("zes") || word.endsWith("ches") || word.endsWith("shes"))) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() > 1 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    // ==================== 渲染 / 写盘 ====================

    private void renderThymeleaf(String templateName, Map<String, Object> ctx, Path target,
                                 FileType type, boolean overwrite, Path baseDir, List<GeneratedFile> sink) {
        try {
            StringWriter writer = new StringWriter();
            thymeleafEngine.process(templateName, new Context(Locale.ROOT, ctx), writer);
            writeFile(target, writer.toString(), type, overwrite, baseDir, sink);
        } catch (TemplateProcessingException e) {
            throw new CodegenException("渲染后端模板失败 [" + templateName + "]: " + e.getMessage());
        }
    }

    private void renderFreemarker(String templateName, Map<String, Object> ctx, Path target,
                                  FileType type, boolean overwrite, Path baseDir, List<GeneratedFile> sink) {
        try {
            Template template = freemarkerConfig.getTemplate(templateName);
            StringWriter writer = new StringWriter();
            template.process(ctx, writer);
            writeFile(target, writer.toString(), type, overwrite, baseDir, sink);
        } catch (IOException | TemplateException e) {
            throw new CodegenException("渲染前端/SQL模板失败 [" + templateName + "]: " + e.getMessage());
        }
    }

    /**
     * 写盘（或标记跳过）。
     *
     * <p>{@code overwrite=false} 且目标文件已存在时：不写盘，仍加入清单并标记 {@code skipped=true}；
     * 否则创建父目录后写入。相对路径以 {@code baseDir} 为基准计算（跨平台分隔符统一为 {@code /}）。
     */
    private void writeFile(Path target, String content, FileType type, boolean overwrite,
                           Path baseDir, List<GeneratedFile> sink) {
        String relativePath = baseDir.relativize(target).toString().replace('\\', '/');
        GeneratedFile file = new GeneratedFile(relativePath, type, content);

        if (!overwrite && Files.exists(target)) {
            file.setSkipped(true);
            file.setContent("/* 已跳过：文件已存在 (overwrite=false) */");
            sink.add(file);
            return;
        }

        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new CodegenException("写盘失败 [" + relativePath + "]: " + e.getMessage());
        }
        sink.add(file);
    }

    // ==================== 命名上下文对象 ====================

    /**
     * 命名推导结果（架构「五、命名规则」），后端 / 前端 / SQL 模板共用。
     */
    @Getter
    public static class Names {
        private final String kebabName;
        private final String pluralKebab;
        private final String pascalName;
        private final String camelName;
        private final String pkgSegment;
        private final String permissionPrefix;
        private final String moduleName;
        private final String menuName;
        private final String menuPath;
        private final String component;
        private final String defineOptionsName;
        private final String restResource;
        private final String apiFnPrefix;
        private final String sqlFileName;
        private final String packageName;

        public Names(String kebabName, String pluralKebab, String pascalName, String camelName,
                     String pkgSegment, String permissionPrefix, String moduleName, String menuName,
                     String menuPath, String component, String defineOptionsName, String restResource,
                     String apiFnPrefix, String sqlFileName, String packageName) {
            this.kebabName = kebabName;
            this.pluralKebab = pluralKebab;
            this.pascalName = pascalName;
            this.camelName = camelName;
            this.pkgSegment = pkgSegment;
            this.permissionPrefix = permissionPrefix;
            this.moduleName = moduleName;
            this.menuName = menuName;
            this.menuPath = menuPath;
            this.component = component;
            this.defineOptionsName = defineOptionsName;
            this.restResource = restResource;
            this.apiFnPrefix = apiFnPrefix;
            this.sqlFileName = sqlFileName;
            this.packageName = packageName;
        }
    }
}
