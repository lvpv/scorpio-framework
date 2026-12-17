package com.lvpb.scorpio.framework.dynamic.ddl;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import com.lvpb.scorpio.framework.dynamic.sql.SafeIdentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 最小方言 DDL 生成（只产出语句，不执行——19 §4.1）。
 *
 * <p>本波覆盖 ANSI / MySQL 引号与常见类型映射；Oracle/SQLServer 后置。</p>
 *
 * @author lvpb
 */
public final class DialectDdlBuilder {

    /**
     * 方言档。
     */
    public enum Dialect {
        ANSI,
        MYSQL
    }

    private final @NonNull Dialect dialect;

    public DialectDdlBuilder(@NonNull Dialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect");
    }

    public static @NonNull DialectDdlBuilder ansi() {
        return new DialectDdlBuilder(Dialect.ANSI);
    }

    public static @NonNull DialectDdlBuilder mysql() {
        return new DialectDdlBuilder(Dialect.MYSQL);
    }

    /**
     * CREATE TABLE。
     */
    public @NonNull String createTable(@NonNull String table, @NonNull List<ColumnDef> columns) {
        return createTable(table, columns, false, null);
    }

    /**
     * CREATE TABLE（可选 IF NOT EXISTS / 表选项，如 MySQL ENGINE）。
     */
    public @NonNull String createTable(
            @NonNull String table,
            @NonNull List<ColumnDef> columns,
            boolean ifNotExists,
            @Nullable String tableOptions) {
        SafeIdentifier tableId = SafeIdentifier.of(table);
        if (columns == null || columns.isEmpty()) {
            throw new FrameworkException(DynamicReason.DDL_INVALID, "建表至少一列");
        }
        List<String> defs = new ArrayList<>(columns.size());
        List<String> pks = new ArrayList<>();
        for (ColumnDef column : columns) {
            defs.add(columnSql(column));
            if (column.primaryKey()) {
                pks.add(quote(column.name()));
            }
        }
        if (!pks.isEmpty()) {
            defs.add("PRIMARY KEY (" + String.join(", ", pks) + ")");
        }
        StringBuilder sql = new StringBuilder("CREATE TABLE ");
        if (ifNotExists) {
            sql.append("IF NOT EXISTS ");
        }
        sql.append(quote(tableId)).append(" (").append(String.join(", ", defs)).append(')');
        if (tableOptions != null && !tableOptions.isBlank()) {
            sql.append(' ').append(tableOptions.trim());
        }
        return sql.toString();
    }

    /**
     * ALTER TABLE ADD COLUMN。
     */
    public @NonNull String addColumn(@NonNull String table, @NonNull ColumnDef column) {
        return "ALTER TABLE " + quote(SafeIdentifier.of(table))
                + " ADD COLUMN " + columnSql(Objects.requireNonNull(column, "column"));
    }

    private @NonNull String columnSql(@NonNull ColumnDef column) {
        StringBuilder sb = new StringBuilder();
        sb.append(quote(column.name())).append(' ').append(sqlType(column));
        if (!column.nullable()) {
            sb.append(" NOT NULL");
        }
        return sb.toString();
    }

    private @NonNull String sqlType(@NonNull ColumnDef column) {
        return switch (column.type()) {
            case BIGINT -> "BIGINT";
            case INT -> "INT";
            case TEXT -> dialect == Dialect.MYSQL ? "LONGTEXT" : "TEXT";
            case BOOLEAN -> dialect == Dialect.MYSQL ? "TINYINT(1)" : "BOOLEAN";
            case TIMESTAMP, DATETIME -> dialect == Dialect.MYSQL ? "DATETIME(3)" : "TIMESTAMP";
            case VARCHAR -> {
                int len = column.length() == null ? 255 : column.length();
                if (len <= 0) {
                    throw new FrameworkException(DynamicReason.DDL_INVALID, "VARCHAR length 非法");
                }
                yield "VARCHAR(" + len + ")";
            }
            case DECIMAL -> {
                int precision = column.length() == null ? 18 : column.length();
                int scale = column.scale() == null ? 2 : column.scale();
                if (precision <= 0 || scale < 0 || scale > precision) {
                    throw new FrameworkException(DynamicReason.DDL_INVALID, "DECIMAL 精度非法");
                }
                yield "DECIMAL(" + precision + "," + scale + ")";
            }
        };
    }

    private @NonNull String quote(@NonNull SafeIdentifier id) {
        return dialect == Dialect.MYSQL ? id.quoted('`') : id.quoted('"');
    }
}
