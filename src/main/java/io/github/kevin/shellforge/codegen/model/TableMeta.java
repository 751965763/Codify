package io.github.kevin.shellforge.codegen.model;

import io.github.kevin.shellforge.codegen.model.ColumnMeta;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 内存表元数据（代码生成核心输入）。
 *
 * <p>由 {@code MetadataService} 从 {@code information_schema} 读取并构建；
 * {@code CodeGenerator} 仅依赖该内存对象完成模板渲染，与数据库解耦。
 * 字段命名与架构设计「三、数据结构 / 五、命名规则」严格一致。
 */
@Getter
@Setter
@NoArgsConstructor
public class TableMeta {

    /** 原始表名（如 {@code t_order_info}）。 */
    private String tableName;

    /** 表注释（候选菜单名）。 */
    private String tableComment;

    /** 字段清单（按 ORDINAL_POSITION 顺序）。 */
    private List<ColumnMeta> columns = new ArrayList<>();

    /** 主键列（首版仅支持单列主键；复合/无主键抛出异常）。 */
    private ColumnMeta primaryKey;

    /** 是否同时存在 {@code created_at} + {@code updated_at}（决定是否 {@code implements HasAudit}）。 */
    private boolean hasAudit;

    /**
     * 推导出的模块包段（如 {@code orderinfo}）。
     * 规则：去前缀（{@code t_}/{@code tbl_}）后转小写并去掉下划线。
     */
    private String pkgSegment;

    /** 生成物固定基包（架构 §3.1）。后端 Java 落盘于 {@code <packageBase>.<pkgSegment>}。 */
    private String packageBase = "io.github.kevin.shellforge.generated";

    /**
     * 可编辑业务列（排除审计字段与主键），供 Create/Update 请求、表单、DTO 使用。
     * 实体类模板使用 {@link #columns}（含主键与审计列）。
     *
     * @return 可编辑列列表，表无字段时返回空列表
     */
    public List<ColumnMeta> getEditableColumns() {
        if (columns == null || columns.isEmpty()) {
            return List.of();
        }
        return columns.stream()
                .filter(c -> !c.isAuditField())
                .filter(c -> !c.isPrimaryKey())
                .toList();
    }
}
