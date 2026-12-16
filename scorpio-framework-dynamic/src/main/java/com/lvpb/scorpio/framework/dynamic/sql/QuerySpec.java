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
 * 参数化查询规格（19 §4.1 首刀：SELECT + WHERE + ORDER + LIMIT）。
 *
 * <p>禁止原始 SQL 片段；过滤值一律 {@code ?} 占位。租户 / 数据权限 / 逻辑删除谓词
 * 由调用方以 {@link #andRawPredicate(String, Object...)} 注入已校验片段（仅框架内部
 * 注入点使用——业务侧应只走列白名单 API）。</p>
 *
 * @author lvpb
 */
public final class QuerySpec {

    private final @NonNull SafeIdentifier table;
    private final @NonNull List<SafeIdentifier> columns = new ArrayList<>();
    private final @NonNull List<String> whereParts = new ArrayList<>();
    private final @NonNull List<Object> params = new ArrayList<>();
    private final @NonNull List<String> orderParts = new ArrayList<>();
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
        whereParts.add(SafeIdentifier.of(column).quoted() + " = ?");
        params.add(value);
        return this;
    }

    public @NonNull QuerySpec in(@NonNull String column, @NonNull Collection<?> values) {
        Objects.requireNonNull(values, "values");
        if (values.isEmpty()) {
            whereParts.add("1 = 0");
            return this;
        }
        String placeholders = String.join(", ", values.stream().map(v -> "?").toList());
        whereParts.add(SafeIdentifier.of(column).quoted() + " IN (" + placeholders + ")");
        params.addAll(values);
        return this;
    }

    public @NonNull QuerySpec like(@NonNull String column, @NonNull String pattern) {
        whereParts.add(SafeIdentifier.of(column).quoted() + " LIKE ?");
        params.add(pattern);
        return this;
    }

    public @NonNull QuerySpec isNull(@NonNull String column) {
        whereParts.add(SafeIdentifier.of(column).quoted() + " IS NULL");
        return this;
    }

    public @NonNull QuerySpec gte(@NonNull String column, @Nullable Object value) {
        whereParts.add(SafeIdentifier.of(column).quoted() + " >= ?");
        params.add(value);
        return this;
    }

    public @NonNull QuerySpec lte(@NonNull String column, @Nullable Object value) {
        whereParts.add(SafeIdentifier.of(column).quoted() + " <= ?");
        params.add(value);
        return this;
    }

    public @NonNull QuerySpec between(@NonNull String column, @Nullable Object from, @Nullable Object to) {
        whereParts.add(SafeIdentifier.of(column).quoted() + " BETWEEN ? AND ?");
        params.add(from);
        params.add(to);
        return this;
    }

    /**
     * 框架注入点：已由 tenant/datapermission 生成的安全谓词（含 {@code ?}）。
     */
    public @NonNull QuerySpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        if (sqlFragment == null || sqlFragment.isBlank()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        whereParts.add("(" + sqlFragment + ")");
        if (fragmentParams != null) {
            for (Object fragmentParam : fragmentParams) {
                params.add(fragmentParam);
            }
        }
        return this;
    }

    public @NonNull QuerySpec orderBy(@NonNull String column, boolean ascending) {
        orderParts.add(SafeIdentifier.of(column).quoted() + (ascending ? " ASC" : " DESC"));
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
        List<Object> bound = new ArrayList<>(params);
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append(columns.get(i).quoted());
        }
        sql.append(" FROM ").append(table.quoted());
        if (!whereParts.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", whereParts));
        }
        if (!orderParts.isEmpty()) {
            sql.append(" ORDER BY ").append(String.join(", ", orderParts));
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
}
