package io.github.kevin.codify.codegen.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 代码生成选项（由前端 {@code POST /api/codegen/generate} 传入）。
 *
 * <p>所有字段提供 getter/setter。{@code moduleName}/{@code menuName}/{@code permissionPrefix}
 * 等依赖表名推导的默认值在 {@code CodeGenerator.resolveNames} 中按空值兜底填充，
 * 故此处仅对静态可确定的字段赋予默认值。
 */
@Getter
@Setter
@NoArgsConstructor
public class GenerateOptions {

    /** 顶层模块名（默认 {@code {menuName}管理}）。 */
    @Size(max = 64, message = "模块名不能超过 64 个字符")
    private String moduleName;

    /** 模块图标（默认 {@code lucide:app-window}）。 */
    @Size(max = 64, message = "模块图标不能超过 64 个字符")
    private String moduleIcon = "lucide:app-window";

    /** 菜单名（默认取表注释，无则取 pascalName）。 */
    @Size(max = 60, message = "菜单名不能超过 60 个字符")
    private String menuName;

    /** 权限码前缀（默认 = kebabName）。 */
    @Pattern(regexp = "^$|[a-z][a-z0-9-]{0,120}", message = "权限码前缀只能使用小写字母、数字与连字符")
    private String permissionPrefix;

    /** 模块排序（默认 50）。 */
    @Min(value = 0, message = "模块排序不能小于 0")
    @Max(value = 9999, message = "模块排序不能超过 9999")
    private int moduleSort = 50;

    /** 菜单排序（默认 10）。 */
    @Min(value = 0, message = "菜单排序不能小于 0")
    @Max(value = 9999, message = "菜单排序不能超过 9999")
    private int menuSort = 10;

    /** 是否生成后端 Java（默认 true）。 */
    private boolean genBackend = true;

    /** 是否生成前端 Vue（默认 true）。 */
    private boolean genFrontend = true;

    /** 是否生成权限 SQL（默认 true）。 */
    private boolean genSql = true;

    /** 覆盖已存在文件（默认 false：跳过并计入清单「已跳过」）。 */
    private boolean overwrite = false;

    @AssertTrue(message = "至少启用一种生成范围")
    public boolean isAtLeastOneOutputEnabled() {
        return genBackend || genFrontend || genSql;
    }
}
