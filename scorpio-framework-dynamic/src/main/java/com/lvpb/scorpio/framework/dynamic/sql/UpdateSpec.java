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
 * @since 2026-12-17
 */
public final class UpdateSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull Map<SafeIdentifier, Object> values = new LinkedHashMap<>();
    private final @NonNull WhereBuilder where = new WhereBuilder();

    private UpdateSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    /**
     * 指定表名。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull UpdateSpec table(@NonNull SafeIdentifier table) {
        return new UpdateSpec(Objects.requireNonNull(table, "table"));
    }

    /**
     * 指定表名。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull UpdateSpec table(@NonNull String table) {
        return table(SafeIdentifier.of(table));
    }

    /**
     * 使用 MySQL 引号和类型。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull UpdateSpec mysql() {
        return quote('`');
    }

    /**
     * 返回本方言的标识符引号。
     *
     * @param quoteChar 引号字符
     * @return 当前对象，便于链式调用
     */
    public @NonNull UpdateSpec quote(char quoteChar) {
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
    public @NonNull UpdateSpec set(@NonNull String column, @Nullable Object value) {
        values.put(SafeIdentifier.of(column), value);
        return this;
    }

    /**
     * 追加等值条件。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull UpdateSpec eq(@NonNull String column, @Nullable Object value) {
        where.eq(column, value);
        return this;
    }

    /**
     * 追加 IN 条件。
     *
     * @param column 列
     * @param values 值列表
     * @return 当前对象，便于链式调用
     */
    public @NonNull UpdateSpec in(@NonNull String column, @NonNull Collection<?> values) {
        where.in(column, values);
        return this;
    }

    /**
     * 追加一段原始条件。
     *
     * @param sqlFragment SQL片段
     * @param fragmentParams 片段参数
     * @return 当前对象，便于链式调用
     */
    public @NonNull UpdateSpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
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
