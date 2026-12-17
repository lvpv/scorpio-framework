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
 * WHERE 片段共享构建（Query / Update / Delete 共用）。
 */
final class WhereBuilder {

    private final List<String> parts = new ArrayList<>();
    private final List<Object> params = new ArrayList<>();

    WhereBuilder eq(@NonNull String column, @Nullable Object value) {
        parts.add(SafeIdentifier.of(column).quoted() + " = ?");
        params.add(value);
        return this;
    }

    WhereBuilder in(@NonNull String column, @NonNull Collection<?> values) {
        Objects.requireNonNull(values, "values");
        if (values.isEmpty()) {
            parts.add("1 = 0");
            return this;
        }
        String placeholders = String.join(", ", values.stream().map(v -> "?").toList());
        parts.add(SafeIdentifier.of(column).quoted() + " IN (" + placeholders + ")");
        params.addAll(values);
        return this;
    }

    WhereBuilder like(@NonNull String column, @NonNull String pattern) {
        parts.add(SafeIdentifier.of(column).quoted() + " LIKE ?");
        params.add(pattern);
        return this;
    }

    WhereBuilder isNull(@NonNull String column) {
        parts.add(SafeIdentifier.of(column).quoted() + " IS NULL");
        return this;
    }

    WhereBuilder gte(@NonNull String column, @Nullable Object value) {
        parts.add(SafeIdentifier.of(column).quoted() + " >= ?");
        params.add(value);
        return this;
    }

    WhereBuilder lte(@NonNull String column, @Nullable Object value) {
        parts.add(SafeIdentifier.of(column).quoted() + " <= ?");
        params.add(value);
        return this;
    }

    WhereBuilder between(@NonNull String column, @Nullable Object from, @Nullable Object to) {
        parts.add(SafeIdentifier.of(column).quoted() + " BETWEEN ? AND ?");
        params.add(from);
        params.add(to);
        return this;
    }

    WhereBuilder andRaw(@NonNull String sqlFragment, Object... fragmentParams) {
        if (sqlFragment == null || sqlFragment.isBlank()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        parts.add("(" + sqlFragment + ")");
        if (fragmentParams != null) {
            for (Object fragmentParam : fragmentParams) {
                params.add(fragmentParam);
            }
        }
        return this;
    }

    boolean isEmpty() {
        return parts.isEmpty();
    }

    void appendTo(@NonNull StringBuilder sql, @NonNull List<Object> bound) {
        if (parts.isEmpty()) {
            return;
        }
        sql.append(" WHERE ").append(String.join(" AND ", parts));
        bound.addAll(params);
    }

    void requireNonEmpty() {
        if (parts.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED, "UPDATE/DELETE 必须带 WHERE");
        }
    }
}
