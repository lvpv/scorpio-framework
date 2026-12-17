package com.lvpb.scorpio.framework.dynamic.ddl;

import com.lvpb.scorpio.framework.dynamic.sql.SafeIdentifier;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 列定义。
 *
 * @param name       列名
 * @param type       抽象类型
 * @param length     VARCHAR/DECIMAL 精度相关；可空
 * @param scale      DECIMAL 小数位；可空
 * @param nullable   是否可空
 * @param primaryKey 是否主键
 *
 * @author lvpb
 * @since 2026-12-17
 */
public record ColumnDef(
        @NonNull SafeIdentifier name,
        @NonNull ColumnType type,
        @Nullable Integer length,
        @Nullable Integer scale,
        boolean nullable,
        boolean primaryKey) {

    /**
     * 校验列名和类型已给出。
     */
    public ColumnDef {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
    }

    /**
     * 用给定参数创建实例。
     *
     * @param name 名称
     * @param type 类型
     * @return 新的实例
     */
    public static @NonNull ColumnDef of(@NonNull String name, @NonNull ColumnType type) {
        return new ColumnDef(SafeIdentifier.of(name), type, null, null, true, false);
    }

    /**
     * 设置字符长度。
     *
     * @param length 长度
     * @return 当前对象，便于链式调用
     */
    public @NonNull ColumnDef length(int length) {
        return new ColumnDef(name, type, length, scale, nullable, primaryKey);
    }

    /**
     * 设置小数位数。
     *
     * @param scale 小数位
     * @return 当前对象，便于链式调用
     */
    public @NonNull ColumnDef scale(int scale) {
        return new ColumnDef(name, type, length, scale, nullable, primaryKey);
    }

    /**
     * 标成不可空。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull ColumnDef notNull() {
        return new ColumnDef(name, type, length, scale, false, primaryKey);
    }

    /**
     * 标成主键，同时不可空。
     *
     * @return 当前对象，便于链式调用
     */
    public @NonNull ColumnDef asPrimaryKey() {
        return new ColumnDef(name, type, length, scale, false, true);
    }
}
