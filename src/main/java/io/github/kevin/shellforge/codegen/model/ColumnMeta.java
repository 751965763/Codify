package io.github.kevin.shellforge.codegen.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 内存字段元数据（代码生成核心输入）。
 *
 * <p>字段语义与 {@code information_schema.columns} 一一对应；{@code javaName}/{@code javaType}
 * 为推导结果（camelCase 字段名、经 {@code TypeMapping} 得出的 Java 类型）。
 */
@Getter
@Setter
@NoArgsConstructor
public class ColumnMeta {

    /** 原始列名（如 {@code order_no}）。 */
    private String columnName;

    /** 推导 Java 字段名（camelCase，如 {@code orderNo}）。 */
    private String javaName;

    /** {@code information_schema.columns.DATA_TYPE}（如 {@code varchar}）。 */
    private String dataType;

    /** {@code COLUMN_TYPE}（含长度/精度，如 {@code varchar(64)}、{@code tinyint(1)}）。 */
    private String columnType;

    /** 由 {@code TypeMapping} 推导的 Java 类型简单名（如 {@code String}/{@code Long}）。 */
    private String javaType;

    /** 是否主键列。 */
    private boolean primaryKey;

    /** 是否可空（{@code NOT NULL} = false）。 */
    private boolean nullable;

    /** 是否自增（主键场景）。 */
    private boolean autoIncrement;

    /** 字段注释（前端列标题 / 表单 label）。 */
    private String comment;

    /** 默认值（用于生成 {@code = 1} 等默认赋值）。 */
    private String columnDefault;

    /** 是否为审计字段（{@code created_at}/{@code updated_at}）。 */
    private boolean auditField;
}
