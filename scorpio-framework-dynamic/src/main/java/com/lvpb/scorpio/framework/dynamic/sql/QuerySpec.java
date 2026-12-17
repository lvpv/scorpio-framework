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
 * 缺省 ANSI 双引号；{@link #mysql()} 切反引号。
 * 函数投影仅白名单：{@link #selectCount()} / {@link #selectCastAsChar} /
 * {@link #selectDateFormat}（固定 {@code %Y-%m-%d %H:%i:%s}）。</p>
 *
 * @author lvpb
 * @since 2026-12-17
 */
public final class QuerySpec {

    /** MySQL DATE_FORMAT 固定样式（禁止调用方传入格式串）。 */
    public static final String MYSQL_DATETIME_PATTERN = "%Y-%m-%d %H:%i:%s";

    private final @NonNull SafeIdentifier table;
    private char quote = '"';
    private final @NonNull List<Projection> projections = new ArrayList<>();
    private final @NonNull WhereBuilder where = new WhereBuilder();
    private final @NonNull List<OrderPart> orderParts = new ArrayList<>();
    private @Nullable Integer limit;
    private @Nullable Integer offset;

    private QuerySpec(@NonNull SafeIdentifier table) {
        this.table = table;
    }

    /**
     * 从已有值转换。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull QuerySpec from(@NonNull SafeIdentifier table) {
        return new QuerySpec(Objects.requireNonNull(table, "table"));
    }

    /**
     * 从已有值转换。
     *
     * @param table 表
     * @return 新的实例
     */
    public static @NonNull QuerySpec from(@NonNull String table) {
        return from(SafeIdentifier.of(table));
    }

    /**
     * MySQL 反引号。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec mysql() {
        return quote('`');
    }

    /**
     * 返回本方言的标识符引号。
     *
     * @param quoteChar 引号字符
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec quote(char quoteChar) {
        this.quote = quoteChar;
        return this;
    }

    /**
     * 指定要查询的列。
     *
     * @param columnNames 列名称
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec select(@NonNull String... columnNames) {
        if (columnNames.length == 0) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        for (String columnName : columnNames) {
            projections.add(Projection.column(SafeIdentifier.of(columnName)));
        }
        return this;
    }

    /**
     * {@code COUNT(1)} 投影（可与其它投影互斥——单独使用）。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec selectCount() {
        projections.add(Projection.count());
        return this;
    }

    /**
     * {@code CAST(col AS CHAR) AS alias}。
     *
     * @param column 列
     * @param alias 表别名
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec selectCastAsChar(@NonNull String column, @NonNull String alias) {
        projections.add(Projection.castAsChar(SafeIdentifier.of(column), SafeIdentifier.of(alias)));
        return this;
    }

    /**
     * MySQL {@code DATE_FORMAT(col, '%Y-%m-%d %H:%i:%s') AS alias}。
     *
     * @param column 列
     * @param alias 表别名
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec selectDateFormat(@NonNull String column, @NonNull String alias) {
        projections.add(Projection.dateFormat(SafeIdentifier.of(column), SafeIdentifier.of(alias)));
        return this;
    }

    /**
     * {@code col AS alias}。
     *
     * @param column 列
     * @param alias 表别名
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec selectAs(@NonNull String column, @NonNull String alias) {
        projections.add(Projection.aliased(SafeIdentifier.of(column), SafeIdentifier.of(alias)));
        return this;
    }

    /**
     * 追加等值条件。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec eq(@NonNull String column, @Nullable Object value) {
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
    public @NonNull QuerySpec in(@NonNull String column, @NonNull Collection<?> values) {
        where.in(column, values);
        return this;
    }

    /**
     * 追加模糊匹配条件。
     *
     * @param column 列
     * @param pattern 模式
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec like(@NonNull String column, @NonNull String pattern) {
        where.like(column, pattern);
        return this;
    }

    /**
     * {@code (c1 LIKE ? OR c2 LIKE ? …)}，同一 pattern 绑定多次。
     *
     * @param columns 列清单
     * @param pattern 模式
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec orLikeAny(@NonNull Collection<String> columns, @NonNull String pattern) {
        where.orLikeAny(columns, pattern);
        return this;
    }

    /**
     * 该列是否按空值匹配。
     *
     * @param column 列
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec isNull(@NonNull String column) {
        where.isNull(column);
        return this;
    }

    /**
     * 追加大于等于条件。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec gte(@NonNull String column, @Nullable Object value) {
        where.gte(column, value);
        return this;
    }

    /**
     * 追加小于等于条件。
     *
     * @param column 列
     * @param value 值
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec lte(@NonNull String column, @Nullable Object value) {
        where.lte(column, value);
        return this;
    }

    /**
     * 追加闭区间条件。
     *
     * @param column 列
     * @param from 起始值
     * @param to 结束值
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec between(@NonNull String column, @Nullable Object from, @Nullable Object to) {
        where.between(column, from, to);
        return this;
    }

    /**
     * 框架注入点：已由 tenant/datapermission 生成的安全谓词（含 {@code ?}）。
     *
     * @param sqlFragment SQL片段
     * @param fragmentParams 片段参数
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec andRawPredicate(@NonNull String sqlFragment, Object... fragmentParams) {
        where.andRaw(sqlFragment, fragmentParams);
        return this;
    }

    /**
     * 指定排序。
     *
     * @param column 列
     * @param ascending 是否升序
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec orderBy(@NonNull String column, boolean ascending) {
        orderParts.add(new OrderPart(SafeIdentifier.of(column), ascending));
        return this;
    }

    /**
     * 限制返回行数。
     *
     * @param limit 行数上限
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec limit(int limit) {
        if (limit < 0) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        this.limit = limit;
        return this;
    }

    /**
     * 指定跳过的行数。
     *
     * @param offset 偏移
     * @return 当前对象，便于链式调用
     */
    public @NonNull QuerySpec offset(int offset) {
        if (offset < 0) {
            throw new FrameworkException(DynamicReason.QUERY_UNSUPPORTED);
        }
        this.offset = offset;
        return this;
    }

    /**
     * 编译为参数化 SQL。
     *
     * @return 结果
     */
    public @NonNull Compiled compile() {
        if (projections.isEmpty()) {
            throw new FrameworkException(DynamicReason.QUERY_EMPTY_PROJECTION);
        }
        List<Object> bound = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < projections.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            projections.get(i).append(sql, quote);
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
        if (Objects.nonNull(limit)) {
            sql.append(" LIMIT ?");
            bound.add(limit);
        }
        if (Objects.nonNull(offset)) {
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

    @FunctionalInterface
    private interface Projection {

        void append(@NonNull StringBuilder sql, char quote);

        static Projection column(SafeIdentifier column) {
            return (sql, quote) -> sql.append(column.quoted(quote));
        }

        static Projection count() {
            return (sql, quote) -> sql.append("COUNT(1)");
        }

        static Projection castAsChar(SafeIdentifier column, SafeIdentifier alias) {
            return (sql, quote) -> sql.append("CAST(")
                    .append(column.quoted(quote))
                    .append(" AS CHAR) AS ")
                    .append(alias.quoted(quote));
        }

        static Projection dateFormat(SafeIdentifier column, SafeIdentifier alias) {
            return (sql, quote) -> sql.append("DATE_FORMAT(")
                    .append(column.quoted(quote))
                    .append(", '")
                    .append(MYSQL_DATETIME_PATTERN)
                    .append("') AS ")
                    .append(alias.quoted(quote));
        }

        static Projection aliased(SafeIdentifier column, SafeIdentifier alias) {
            return (sql, quote) -> sql.append(column.quoted(quote))
                    .append(" AS ")
                    .append(alias.quoted(quote));
        }
    }
}
