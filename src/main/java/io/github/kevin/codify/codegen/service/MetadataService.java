package io.github.kevin.codify.codegen.service;

import io.github.kevin.codify.codegen.dictionary.TypeMapping;
import io.github.kevin.codify.codegen.exception.CodegenException;
import io.github.kevin.codify.codegen.model.ColumnMeta;
import io.github.kevin.codify.codegen.model.TableMeta;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 元数据服务：直查 {@code information_schema} 产出内存 {@link TableMeta}。
 *
 * <p>刻意不引入 MP AutoGenerator，自管查询并排除系统表 / 关联表（架构「十、共享知识」）。
 * 仅负责「DB → 内存模型」转换；模板渲染与写盘全在 {@link CodeGenerator}，二者解耦。
 */
@Service
@RequiredArgsConstructor
public class MetadataService {

    private final JdbcTemplate jdbcTemplate;

    /** 表清单查询：排除 sys_ 前缀系统表与已知关联表，按表名排序。 */
    private static final String LIST_TABLES_SQL =
            "SELECT TABLE_NAME, TABLE_COMMENT FROM information_schema.tables "
            + "WHERE table_schema = DATABASE() "
            + "AND table_name NOT LIKE 'sys\\_%' "
            + "AND table_name NOT IN ('user_role','role_permission','card_knowledge_point',"
            + "'exam_question_org','practice_command','flyway_schema_history') "
            + "ORDER BY TABLE_NAME";

    /** 字段清单查询：按 ORDINAL_POSITION 顺序。 */
    private static final String LIST_COLUMNS_SQL =
            "SELECT COLUMN_NAME, COLUMN_TYPE, DATA_TYPE, IS_NULLABLE, COLUMN_KEY, EXTRA, "
            + "COLUMN_COMMENT, COLUMN_DEFAULT "
            + "FROM information_schema.columns "
            + "WHERE table_schema = DATABASE() AND table_name = ? "
            + "ORDER BY ORDINAL_POSITION";

    /** 表注释查询。 */
    private static final String TABLE_COMMENT_SQL =
            "SELECT TABLE_COMMENT FROM information_schema.tables "
            + "WHERE table_schema = DATABASE() AND table_name = ?";

    /** 查询所有可生成表（已排除系统 / 关联表）。 */
    @Transactional(readOnly = true)
    public List<TableMeta> listTables() {
        return jdbcTemplate.query(LIST_TABLES_SQL, (rs, i) -> {
            TableMeta meta = new TableMeta();
            meta.setTableName(rs.getString("TABLE_NAME"));
            meta.setTableComment(rs.getString("TABLE_COMMENT"));
            return meta;
        });
    }

    /**
     * 读取单表完整元数据（含字段清单、主键、审计标记、包段）。
     *
     * @param tableName 原始表名
     * @return 完整 {@link TableMeta}
     * @throws CodegenException 表无主键（首版不支持）时抛出
     */
    @Transactional(readOnly = true)
    public TableMeta getTableMeta(String tableName) {
        List<ColumnMeta> columns = jdbcTemplate.query(LIST_COLUMNS_SQL, COLUMN_META_ROW_MAPPER, tableName);

        TableMeta meta = new TableMeta();
        meta.setTableName(tableName);
        meta.setTableComment(fetchTableComment(tableName));
        meta.setColumns(columns);
        meta.setPkgSegment(derivePkgSegment(tableName));

        ColumnMeta primaryKey = columns.stream()
                .filter(ColumnMeta::isPrimaryKey)
                .findFirst()
                .orElse(null);
        if (primaryKey == null) {
            throw new CodegenException("表 " + tableName + " 无主键，首版不支持");
        }
        meta.setPrimaryKey(primaryKey);

        boolean hasCreatedAt = columns.stream().anyMatch(c -> "created_at".equals(c.getColumnName()));
        boolean hasUpdatedAt = columns.stream().anyMatch(c -> "updated_at".equals(c.getColumnName()));
        meta.setHasAudit(hasCreatedAt && hasUpdatedAt);

        return meta;
    }

    private String fetchTableComment(String tableName) {
        try {
            return jdbcTemplate.queryForObject(TABLE_COMMENT_SQL, String.class, tableName);
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== 行映射 / 命名推导 ====================

    private static final RowMapper<ColumnMeta> COLUMN_META_ROW_MAPPER = (rs, i) -> {
        ColumnMeta column = new ColumnMeta();
        column.setColumnName(rs.getString("COLUMN_NAME"));
        column.setColumnType(rs.getString("COLUMN_TYPE"));
        column.setDataType(rs.getString("DATA_TYPE"));
        column.setNullable("YES".equals(rs.getString("IS_NULLABLE")));
        column.setPrimaryKey("PRI".equals(rs.getString("COLUMN_KEY")));
        String extra = rs.getString("EXTRA");
        column.setAutoIncrement(extra != null && extra.toLowerCase(Locale.ROOT).contains("auto_increment"));
        column.setComment(rs.getString("COLUMN_COMMENT"));
        column.setColumnDefault(rs.getString("COLUMN_DEFAULT"));
        column.setJavaName(toCamelCase(column.getColumnName()));
        column.setJavaType(TypeMapping.toJavaType(column.getDataType(), column.getColumnType()));
        String colName = column.getColumnName();
        column.setAuditField("created_at".equals(colName) || "updated_at".equals(colName));
        return column;
    };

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

    /** 包段：去前缀后去掉下划线（如 {@code order_info} → {@code orderinfo}）。 */
    private static String derivePkgSegment(String tableName) {
        return stripPrefix(tableName).replace("_", "");
    }

    /** snake_case → camelCase（如 {@code order_no} → {@code orderNo}）。 */
    static String toCamelCase(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        String[] parts = name.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (i == 0) {
                sb.append(part);
            } else {
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
