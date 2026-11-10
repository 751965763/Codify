package io.github.kevin.shellforge.codegen.model;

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
    private String moduleName;

    /** 模块图标（默认 {@code lucide:app-window}）。 */
    private String moduleIcon = "lucide:app-window";

    /** 菜单名（默认取表注释，无则取 pascalName）。 */
    private String menuName;

    /** 权限码前缀（默认 = kebabName）。 */
    private String permissionPrefix;

    /** 模块排序（默认 50）。 */
    private int moduleSort = 50;

    /** 菜单排序（默认 10）。 */
    private int menuSort = 10;

    /** 是否生成后端 Java（默认 true）。 */
    private boolean genBackend = true;

    /** 是否生成前端 Vue（默认 true）。 */
    private boolean genFrontend = true;

    /** 是否生成权限 SQL（默认 true）。 */
    private boolean genSql = true;

    /** 覆盖已存在文件（默认 false：跳过并计入清单「已跳过」）。 */
    private boolean overwrite = false;
}
