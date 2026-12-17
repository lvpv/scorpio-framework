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
 * WHERE 片段共享构建（Query / Update / Delete 共用）。引号在 append 时按方言落地。
 *
 * @author lvpb
 * @since 2026-12-17
 */
final class WhereBuilder {

    private final List<Part> parts = new ArrayList<>();

    WhereBuilder eq(@NonNull String column, @Nullable Object value) {
        parts.add(Part.eq(column, value));
        return this;
    }

    WhereBuilder in(@NonNull String column, @NonNull Collection<?> values) {
        Objects.requireNonNull(values, "values");
        parts.add(Part.in(column, List.copyOf(values)));
        return this;
    }

    WhereBuilder like(@NonNull String column, @NonNull String pattern) {
        parts.add(Part.like(column, pattern));
        return this;
    }

    WhereBuilder orLikeAny(@NonNull Collection<String> columns, @NonNull String pattern) {
        Objects.requireNonNull(columns, "columns");
        Objects.requireNonNull(pattern, "pattern");
        if (columns.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED, "orLikeAny 列为空");
        }
        parts.add(Part.orLikeAny(List.copyOf(columns), pattern));
        return this;
    }

    WhereBuilder isNull(@NonNull String column) {
        parts.add(Part.isNull(column));
        return this;
    }

    WhereBuilder gte(@NonNull String column, @Nullable Object value) {
        parts.add(Part.op(column, ">=", value));
        return this;
    }

    WhereBuilder lte(@NonNull String column, @Nullable Object value) {
        parts.add(Part.op(column, "<=", value));
        return this;
    }

    WhereBuilder between(@NonNull String column, @Nullable Object from, @Nullable Object to) {
        parts.add(Part.between(column, from, to));
        return this;
    }

    WhereBuilder andRaw(@NonNull String sqlFragment, Object... fragmentParams) {
        if (Objects.isNull(sqlFragment) || sqlFragment.isBlank()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        List<Object> bound = new ArrayList<>();
        if (Objects.nonNull(fragmentParams)) {
            for (Object fragmentParam : fragmentParams) {
                bound.add(fragmentParam);
            }
        }
        parts.add(Part.raw(sqlFragment, bound));
        return this;
    }

    boolean isEmpty() {
        return parts.isEmpty();
    }

    void appendTo(@NonNull StringBuilder sql, @NonNull List<Object> bound, char quote) {
        if (parts.isEmpty()) {
            return;
        }
        sql.append(" WHERE ");
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sql.append(" AND ");
            }
            parts.get(i).append(sql, bound, quote);
        }
    }

    void requireNonEmpty() {
        if (parts.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED, "UPDATE/DELETE 必须带 WHERE");
        }
    }

    @FunctionalInterface
    private interface Part {

        void append(@NonNull StringBuilder sql, @NonNull List<Object> bound, char quote);

        static Part eq(String column, Object value) {
            return (sql, bound, quote) -> {
                sql.append(SafeIdentifier.of(column).quoted(quote)).append(" = ?");
                bound.add(value);
            };
        }

        static Part op(String column, String operator, Object value) {
            return (sql, bound, quote) -> {
                sql.append(SafeIdentifier.of(column).quoted(quote)).append(' ').append(operator).append(" ?");
                bound.add(value);
            };
        }

        static Part like(String column, String pattern) {
            return (sql, bound, quote) -> {
                sql.append(SafeIdentifier.of(column).quoted(quote)).append(" LIKE ?");
                bound.add(pattern);
            };
        }

        static Part orLikeAny(List<String> columns, String pattern) {
            return (sql, bound, quote) -> {
                sql.append('(');
                for (int i = 0; i < columns.size(); i++) {
                    if (i > 0) {
                        sql.append(" OR ");
                    }
                    sql.append(SafeIdentifier.of(columns.get(i)).quoted(quote)).append(" LIKE ?");
                    bound.add(pattern);
                }
                sql.append(')');
            };
        }

        static Part isNull(String column) {
            return (sql, bound, quote) ->
                    sql.append(SafeIdentifier.of(column).quoted(quote)).append(" IS NULL");
        }

        static Part between(String column, Object from, Object to) {
            return (sql, bound, quote) -> {
                sql.append(SafeIdentifier.of(column).quoted(quote)).append(" BETWEEN ? AND ?");
                bound.add(from);
                bound.add(to);
            };
        }

        static Part in(String column, List<Object> values) {
            return (sql, bound, quote) -> {
                if (values.isEmpty()) {
                    sql.append("1 = 0");
                    return;
                }
                sql.append(SafeIdentifier.of(column).quoted(quote)).append(" IN (");
                for (int i = 0; i < values.size(); i++) {
                    if (i > 0) {
                        sql.append(", ");
                    }
                    sql.append('?');
                    bound.add(values.get(i));
                }
                sql.append(')');
            };
        }

        static Part raw(String fragment, List<Object> params) {
            return (sql, bound, quote) -> {
                sql.append('(').append(fragment).append(')');
                bound.addAll(params);
            };
        }
    }
}
