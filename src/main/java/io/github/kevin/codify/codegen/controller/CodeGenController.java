package io.github.kevin.codify.codegen.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.codegen.model.GenerateOptions;
import io.github.kevin.codify.codegen.model.GeneratedFile;
import io.github.kevin.codify.codegen.model.TableMeta;
import io.github.kevin.codify.codegen.service.CodeGenerator;
import io.github.kevin.codify.codegen.service.MetadataService;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 代码生成控制器（编排 {@link MetadataService} 与 {@link CodeGenerator}）。
 *
 * <p>对齐 {@code UserController} 风格：{@code @RestController @RequestMapping("/api") @RequiredArgsConstructor}；
 * 写操作受 {@code @SaCheckPermission} 保护并标记 {@code @OperationLog}。
 * 端点：
 * <ul>
 *   <li>{@code GET /api/codegen/tables} — 可生成表清单</li>
 *   <li>{@code GET /api/codegen/tables/{table}/columns} — 单表字段元数据</li>
 *   <li>{@code POST /api/codegen/generate} — 渲染并写盘</li>
 * </ul>
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CodeGenController {

    private final MetadataService metadataService;
    private final CodeGenerator codeGenerator;

    /** 生成物写盘基址（默认项目根，可经配置覆盖）。 */
    @Value("${codify.codegen.output.base-dir:.}")
    private String baseDir;

    /** 可生成表清单（已排除系统 / 关联表）。 */
    @SaCheckPermission("codegen:list")
    @GetMapping("/codegen/tables")
    public R<List<TableMeta>> tables() {
        return R.ok(metadataService.listTables());
    }

    /** 单表字段元数据（主键 / 类型 / 可空 / 注释）。 */
    @SaCheckPermission("codegen:list")
    @GetMapping("/codegen/tables/{table}/columns")
    public R<TableMeta> columns(@PathVariable("table") String table) {
        return R.ok(metadataService.getTableMeta(table));
    }

    /** 渲染并写盘（依据表元数据 + 生成选项）。 */
    @SaCheckPermission("codegen:generate")
    @OperationLog(type = OperTypeEnum.ADD, value = "代码生成", menuName = "代码生成")
    @PostMapping("/codegen/generate")
    public R<List<GeneratedFile>> generate(@Valid @RequestBody GenerateRequest request) {
        Path basePath = Paths.get(baseDir);
        TableMeta meta = metadataService.getTableMeta(request.getTableName());
        List<GeneratedFile> files = codeGenerator.generate(meta, request.getOptions(), basePath);
        return R.ok(files);
    }

    /** 代码生成请求体。 */
    public static class GenerateRequest {
        /** 目标表名（原始名，如 {@code t_order_info}）。 */
        @NotBlank(message = "表名不能为空")
        @Size(max = 64, message = "表名不能超过 64 个字符")
        @Pattern(regexp = "[A-Za-z_][A-Za-z0-9_]{0,63}", message = "表名格式不合法")
        private String tableName;
        /** 生成选项（含模块名 / 菜单名 / 范围 / 覆盖开关）。 */
        @NotNull(message = "生成选项不能为空")
        @Valid
        private GenerateOptions options = new GenerateOptions();

        public String getTableName() {
            return tableName;
        }

        public void setTableName(String tableName) {
            this.tableName = tableName;
        }

        public GenerateOptions getOptions() {
            return options;
        }

        public void setOptions(GenerateOptions options) {
            this.options = options;
        }
    }
}
