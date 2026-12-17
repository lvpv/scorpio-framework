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
 * 最小方言 DDL 生成。只产出语句，不执行。
 *
 * <p>当前生成 ANSI / MySQL 引号和常见类型。Oracle、SQL Server 尚未覆盖。</p>
 *
 * @author lvpb
 * @since 2026-12-17
 */
public final class DialectDdlBuilder {

    /**
     * 方言档。
     */
    public enum Dialect {
        /** ANSI SQL。 */
        ANSI,
        /** MySQL。 */
        MYSQL
    }

    private final @NonNull Dialect dialect;

    /**
     * 按指定方言创建 DDL 生成器。
     *
     * @param dialect 方言
     */
    public DialectDdlBuilder(@NonNull Dialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect");
    }

    /**
     * 使用 ANSI 引号和类型。
     *
     * @return 新的生成器
     */
    public static @NonNull DialectDdlBuilder ansi() {
        return new DialectDdlBuilder(Dialect.ANSI);
    }

    /**
     * 使用 MySQL 引号和类型。
     *
     * @return 新的生成器
     */
    public static @NonNull DialectDdlBuilder mysql() {
        return new DialectDdlBuilder(Dialect.MYSQL);
    }

    /**
     * CREATE TABLE。
     *
     * @param table 表
     * @param columns 列清单
     * @return 文本
     */
    public @NonNull String createTable(@NonNull String table, @NonNull List<ColumnDef> columns) {
        return createTable(table, columns, false, null);
    }

    /**
     * CREATE TABLE（可选 IF NOT EXISTS / 表选项，如 MySQL ENGINE）。
     *
     * @param table 表
     * @param columns 列清单
     * @param ifNotExists 不存在时才创建
     * @param tableOptions 表选项
     * @return 文本
     */
    public @NonNull String createTable(
            @NonNull String table,
            @NonNull List<ColumnDef> columns,
            boolean ifNotExists,
            @Nullable String tableOptions) {
        SafeIdentifier tableId = SafeIdentifier.of(table);
        if (Objects.isNull(columns) || columns.isEmpty()) {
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
        if (Objects.nonNull(tableOptions) && !tableOptions.isBlank()) {
            sql.append(' ').append(tableOptions.trim());
        }
        return sql.toString();
    }

    /**
     * ALTER TABLE ADD COLUMN。
     *
     * @param table 表
     * @param column 列
     * @return 文本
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
                int len = Objects.isNull(column.length()) ? 255 : column.length();
                if (len <= 0) {
                    throw new FrameworkException(DynamicReason.DDL_INVALID, "VARCHAR length 非法");
                }
                yield "VARCHAR(" + len + ")";
            }
            case DECIMAL -> {
                int precision = Objects.isNull(column.length()) ? 18 : column.length();
                int scale = Objects.isNull(column.scale()) ? 2 : column.scale();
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
