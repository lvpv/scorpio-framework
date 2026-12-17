package com.lvpb.scorpio.framework.dynamic.sql;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 参数化 DELETE（必须带 WHERE——禁止全表删除）。
 *
 * @author lvpb
 */
public final class DeleteSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull WhereBuilder where = new WhereBuilder();

    private DeleteSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    public static @NonNull DeleteSpec from(@NonNull SafeIdentifier table) {
        return new DeleteSpec(Objects.requireNonNull(table, "table"));
    }

    public static @NonNull DeleteSpec from(@NonNull String table) {
        return from(SafeIdentifier.of(table));
    }

    public @NonNull DeleteSpec mysql() {
        return quote('`');
    }

    public @NonNull DeleteSpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    public @NonNull DeleteSpec eq(@NonNull String column, @Nullable Object value) {
        where.eq(column, value);
        return this;
    }

    public @NonNull DeleteSpec in(@NonNull String column, @NonNull Collection<?> values) {
        where.in(column, values);
        return this;
    }

    public @NonNull DeleteSpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
        return this;
    }

    public @NonNull Compiled compile() {
        where.requireNonEmpty();
        List<Object> bound = new ArrayList<>();
        StringBuilder sql = new StringBuilder("DELETE FROM ").append(table.quoted(quote));
        where.appendTo(sql, bound, quote);
        return new Compiled(sql.toString(), List.copyOf(bound));
    }

    public record Compiled(@NonNull String sql, @NonNull List<Object> params) {
    }
}
