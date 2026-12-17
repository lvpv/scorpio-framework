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
 * @since 2026-12-17
 */
public final class InsertSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull Map<SafeIdentifier, Object> values = new LinkedHashMap<>();

    private InsertSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    /**
     * 指定写入的表。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull InsertSpec into(@NonNull SafeIdentifier table) {
        return new InsertSpec(Objects.requireNonNull(table, "table"));
    }

    /**
     * 指定写入的表。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull InsertSpec into(@NonNull String table) {
        return into(SafeIdentifier.of(table));
    }

    /**
     * 使用 MySQL 引号和类型。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull InsertSpec mysql() {
        return quote('`');
    }

    /**
     * 返回本方言的标识符引号。
     *
     * @param quoteChar 引号字符
     * @return 当前对象，便于链式调用
     */
    public @NonNull InsertSpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    /**
     * 设置字段值。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull InsertSpec set(@NonNull String column, @Nullable Object value) {
        values.put(SafeIdentifier.of(column), value);
        return this;
    }

    /**
     * 编译成带参数的 SQL。
     *
     * @return 结果
     */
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
