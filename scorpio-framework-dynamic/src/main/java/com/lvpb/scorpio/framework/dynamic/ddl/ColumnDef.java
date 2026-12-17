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
 */
public record ColumnDef(
        @NonNull SafeIdentifier name,
        @NonNull ColumnType type,
        @Nullable Integer length,
        @Nullable Integer scale,
        boolean nullable,
        boolean primaryKey) {

    public ColumnDef {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
    }

    public static @NonNull ColumnDef of(@NonNull String name, @NonNull ColumnType type) {
        return new ColumnDef(SafeIdentifier.of(name), type, null, null, true, false);
    }

    public @NonNull ColumnDef length(int length) {
        return new ColumnDef(name, type, length, scale, nullable, primaryKey);
    }

    public @NonNull ColumnDef scale(int scale) {
        return new ColumnDef(name, type, length, scale, nullable, primaryKey);
    }

    public @NonNull ColumnDef notNull() {
        return new ColumnDef(name, type, length, scale, false, primaryKey);
    }

    public @NonNull ColumnDef asPrimaryKey() {
        return new ColumnDef(name, type, length, scale, false, true);
    }
}
