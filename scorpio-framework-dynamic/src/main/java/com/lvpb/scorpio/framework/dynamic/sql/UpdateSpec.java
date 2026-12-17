package com.lvpb.scorpio.framework.dynamic.sql;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 参数化 UPDATE（必须带 WHERE——禁止全表更新）。
 *
 * @author lvpb
 */
public final class UpdateSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull Map<SafeIdentifier, Object> values = new LinkedHashMap<>();
    private final @NonNull WhereBuilder where = new WhereBuilder();

    private UpdateSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    public static @NonNull UpdateSpec table(@NonNull SafeIdentifier table) {
        return new UpdateSpec(Objects.requireNonNull(table, "table"));
    }

    public static @NonNull UpdateSpec table(@NonNull String table) {
        return table(SafeIdentifier.of(table));
    }

    public @NonNull UpdateSpec mysql() {
        return quote('`');
    }

    public @NonNull UpdateSpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    public @NonNull UpdateSpec set(@NonNull String column, @Nullable Object value) {
        values.put(SafeIdentifier.of(column), value);
        return this;
    }

    public @NonNull UpdateSpec eq(@NonNull String column, @Nullable Object value) {
        where.eq(column, value);
        return this;
    }

    public @NonNull UpdateSpec in(@NonNull String column, @NonNull Collection<?> values) {
        where.in(column, values);
        return this;
    }

    public @NonNull UpdateSpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
        return this;
    }

    public @NonNull Compiled compile() {
        if (values.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        where.requireNonEmpty();
        List<Object> bound = new ArrayList<>();
        StringBuilder sql = new StringBuilder("UPDATE ").append(table.quoted(quote)).append(" SET ");
        int i = 0;
        for (Map.Entry<SafeIdentifier, Object> entry : values.entrySet()) {
            if (i++ > 0) {
                sql.append(", ");
            }
            sql.append(entry.getKey().quoted(quote)).append(" = ?");
            bound.add(entry.getValue());
        }
        where.appendTo(sql, bound, quote);
        return new Compiled(sql.toString(), List.copyOf(bound));
    }

    public record Compiled(@NonNull String sql, @NonNull List<Object> params) {
    }
}
