package com.lvpb.scorpio.framework.dynamic.sql;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 参数化 INSERT（动态表写路径——禁止原始列名/SQL 片段）。
 *
 * @author lvpb
 */
public final class InsertSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull Map<SafeIdentifier, Object> values = new LinkedHashMap<>();

    private InsertSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    public static @NonNull InsertSpec into(@NonNull SafeIdentifier table) {
        return new InsertSpec(Objects.requireNonNull(table, "table"));
    }

    public static @NonNull InsertSpec into(@NonNull String table) {
        return into(SafeIdentifier.of(table));
    }

    public @NonNull InsertSpec mysql() {
        return quote('`');
    }

    public @NonNull InsertSpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    public @NonNull InsertSpec set(@NonNull String column, @Nullable Object value) {
        values.put(SafeIdentifier.of(column), value);
        return this;
    }

    public @NonNull Compiled compile() {
        if (values.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        List<String> cols = new ArrayList<>(values.size());
        List<String> placeholders = new ArrayList<>(values.size());
        List<Object> params = new ArrayList<>(values.size());
        for (Map.Entry<SafeIdentifier, Object> entry : values.entrySet()) {
            cols.add(entry.getKey().quoted(quote));
            placeholders.add("?");
            params.add(entry.getValue());
        }
        String sql = "INSERT INTO " + table.quoted(quote)
                + " (" + String.join(", ", cols) + ") VALUES ("
                + String.join(", ", placeholders) + ")";
        return new Compiled(sql, List.copyOf(params));
    }

    /**
     * @param sql    参数化 SQL
     * @param params 按序参数
     */
    public record Compiled(@NonNull String sql, @NonNull List<Object> params) {
    }
}
