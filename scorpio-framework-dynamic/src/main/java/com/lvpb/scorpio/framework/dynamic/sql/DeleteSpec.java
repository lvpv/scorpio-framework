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
 * @since 2026-12-17
 */
public final class DeleteSpec {

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull WhereBuilder where = new WhereBuilder();

    private DeleteSpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    /**
     * 从已有值转换。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull DeleteSpec from(@NonNull SafeIdentifier table) {
        return new DeleteSpec(Objects.requireNonNull(table, "table"));
    }

    /**
     * 从已有值转换。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull DeleteSpec from(@NonNull String table) {
        return from(SafeIdentifier.of(table));
    }

    /**
     * 使用 MySQL 引号和类型。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull DeleteSpec mysql() {
        return quote('`');
    }

    /**
     * 返回本方言的标识符引号。
     *
     * @param quoteChar 引号字符
     * @return 当前对象，便于链式调用
     */
    public @NonNull DeleteSpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    /**
     * 追加等值条件。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull DeleteSpec eq(@NonNull String column, @Nullable Object value) {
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
    public @NonNull DeleteSpec in(@NonNull String column, @NonNull Collection<?> values) {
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
    public @NonNull DeleteSpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
        return this;
    }

    /**
     * 编译成带参数的 SQL。
     *
     * @return 结果
     */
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
