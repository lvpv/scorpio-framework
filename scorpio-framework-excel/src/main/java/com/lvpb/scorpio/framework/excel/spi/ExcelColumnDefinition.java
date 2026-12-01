package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

/**
 * 导出列定义（32 号 Q3——注册式与注解式共用的列模型）。
 *
 * @author lvpb
 */
public record ExcelColumnDefinition(
        String fieldName,
        String columnName,
        String columnType,
        int width,
        int orderNum,
        @Nullable String dateFormat,
        @Nullable String numberFormat,
        @Nullable String dictType,
        @Nullable String maskType,
        @Nullable String permissionCode) {

    /**
     * 列类型常量（39 号 5.6）。
     */
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_NUMBER = "NUMBER";
    public static final String TYPE_DATE = "DATE";
    public static final String TYPE_BOOLEAN = "BOOLEAN";
    public static final String TYPE_DICT = "DICT";
    public static final String TYPE_IMAGE = "IMAGE";
}
