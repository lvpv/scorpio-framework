package com.lvpb.scorpio.framework.dynamic.sql;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 参数化查询规格（19 §4.1：SELECT + WHERE + ORDER + LIMIT）。
 *
 * <p>禁止原始 SQL 片段；过滤值一律 {@code ?} 占位。租户 / 数据权限 / 逻辑删除谓词
 * 由 {@link IsolationPredicates} 或 {@link #andRawPredicate(String, Object...)} 注入。
 * 缺省 ANSI 双引号；{@link #mysql()} 切反引号。</p>
 *
 * @author lvpb
 */
public final class QuerySpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull List<SafeIdentifier> columns = new ArrayList<>();
    private final @NonNull WhereBuilder where = new WhereBuilder();
    private final @NonNull List<OrderPart> orderParts = new ArrayList<>();
    private @Nullable Integer limit;
    private @Nullable Integer offset;

    private QuerySpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    public static @NonNull QuerySpec from(@NonNull SafeIdentifier table) {
        return new QuerySpec(Objects.requireNonNull(table, "table"));
    }

    public static @NonNull QuerySpec from(@NonNull String table) {
        return from(SafeIdentifier.of(table));
    }

    /**
     * MySQL 反引号。
     */
    public @NonNull QuerySpec mysql() {
        return quote('`');
    }

    public @NonNull QuerySpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    public @NonNull QuerySpec select(@NonNull String... columnNames) {
        if (columnNames.length == 0) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        for (String columnName : columnNames) {
            columns.add(SafeIdentifier.of(columnName));
        }
        return this;
    }

    public @NonNull QuerySpec eq(@NonNull String column, @Nullable Object value) {
        where.eq(column, value);
        return this;
    }

    public @NonNull QuerySpec in(@NonNull String column, @NonNull Collection<?> values) {
        where.in(column, values);
        return this;
    }

    public @NonNull QuerySpec like(@NonNull String column, @NonNull String pattern) {
        where.like(column, pattern);
        return this;
    }

    public @NonNull QuerySpec isNull(@NonNull String column) {
        where.isNull(column);
        return this;
    }

    public @NonNull QuerySpec gte(@NonNull String column, @Nullable Object value) {
        where.gte(column, value);
        return this;
    }

    public @NonNull QuerySpec lte(@NonNull String column, @Nullable Object value) {
        where.lte(column, value);
        return this;
    }

    public @NonNull QuerySpec between(@NonNull String column, @Nullable Object from, @Nullable Object to) {
        where.between(column, from, to);
        return this;
    }

    /**
     * 框架注入点：已由 tenant/datapermission 生成的安全谓词（含 {@code ?}）。
     */
    public @NonNull QuerySpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
        return this;
    }

    public @NonNull QuerySpec orderBy(@NonNull String column, boolean ascending) {
        orderParts.add(new OrderPart(SafeIdentifier.of(column), ascending));
        return this;
    }

    public @NonNull QuerySpec limit(int limit) {
        if (limit < 0) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        this.limit = limit;
        return this;
    }

    public @NonNull QuerySpec offset(int offset) {
        if (offset < 0) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        this.offset = offset;
        return this;
    }

    /**
     * 编译为参数化 SQL。
     */
    public @NonNull Compiled compile() {
        if (columns.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        List<Object> bound = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append(columns.get(i).quoted(quote));
        }
        sql.append(" FROM ").append(table.quoted(quote));
        where.appendTo(sql, bound, quote);
        if (!orderParts.isEmpty()) {
            sql.append(" ORDER BY ");
            for (int i = 0; i < orderParts.size(); i++) {
                if (i > 0) {
                    sql.append(", ");
                }
                OrderPart part = orderParts.get(i);
                sql.append(part.column().quoted(quote)).append(part.ascending() ? " ASC" : " DESC");
            }
        }
        if (limit != null) {
            sql.append(" LIMIT ?");
            bound.add(limit);
        }
        if (offset != null) {
            sql.append(" OFFSET ?");
            bound.add(offset);
        }
        return new Compiled(sql.toString(), List.copyOf(bound));
    }

    /**
     * 编译结果。
     *
     * @param sql    参数化 SQL
     * @param params 按序参数
     */
    public record Compiled(@NonNull String sql, @NonNull List<Object> params) {
    }

    private record OrderPart(@NonNull SafeIdentifier column, boolean ascending) {
    }
}
