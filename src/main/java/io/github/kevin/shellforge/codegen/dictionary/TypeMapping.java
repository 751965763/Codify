package io.github.kevin.shellforge.codegen.dictionary;

import java.util.Locale;
import lombok.extern.slf4j.Slf4j;

/**
 * 数据库类型 → Java 类型映射（架构「六、类型映射」）。
 *
 * <p>判定逻辑：<b>先判 {@code COLUMN_TYPE} 特例，再按 {@code DATA_TYPE} 兜底</b>。
 * 未知类型回退为 {@code String} 并打印告警日志，保证生成物始终可编译。
 * 新增数据库类型只需在此处扩展，模板不各自硬编码（架构「十、共享知识 #2」）。
 */
@Slf4j
public final class TypeMapping {

    private TypeMapping() {
    }

    /**
     * 将数据库列类型映射为 Java 类型简单名。
     *
     * @param dataType     {@code information_schema.columns.DATA_TYPE}（如 {@code varchar}）
     * @param columnType   {@code COLUMN_TYPE}（含长度/精度，如 {@code tinyint(1)}）
     * @return Java 类型简单名（如 {@code String}/{@code Long}/{@code LocalDateTime}）
     */
    public static String toJavaType(String dataType, String columnType) {
        String dt = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
        String ct = columnType == null ? "" : columnType.toLowerCase(Locale.ROOT);

        // ===== 1. COLUMN_TYPE 特例优先 =====
        if (ct.startsWith("tinyint(1)")) {
            return "Boolean";
        }
        if (ct.startsWith("bit")) {
            return "Boolean";
        }

        // ===== 2. 按 DATA_TYPE 兜底 =====
        switch (dt) {
            case "varchar":
            case "char":
            case "text":
            case "tinytext":
            case "mediumtext":
            case "longtext":
            case "json":
            case "enum":
            case "set":
                return "String";
            case "bigint":
                return "Long";
            case "int":
            case "integer":
            case "mediumint":
            case "smallint":
                return "Integer";
            case "tinyint":
                return "Integer";
            case "datetime":
            case "timestamp":
                return "LocalDateTime";
            case "date":
                return "LocalDate";
            case "time":
                return "LocalTime";
            case "decimal":
            case "numeric":
            case "double":
            case "float":
                return "BigDecimal";
            default:
                log.warn("未知的数据库类型 dataType={}, columnType={}，回退为 String", dataType, columnType);
                return "String";
        }
    }
}
