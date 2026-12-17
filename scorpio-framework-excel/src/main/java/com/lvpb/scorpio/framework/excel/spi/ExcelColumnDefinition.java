package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

/**
 * 导出/导入列定义。表头按 {@link #columnName()} 对齐，行数据按 {@link #fieldName()} 交给调用方。
 *
 * <p>字段权限不在本模型裁剪，调用方组列前自行去掉不可见列。
 * {@link #longText()} 为真，或单元格整数超过 JS 安全整数时，写出为文本。</p>
 *
 * @param fieldName    字段名（行 Map 的键）
 * @param columnName   表头名（匹配时去掉末尾必填标记 *）
 * @param columnType   TEXT / NUMBER / DATE / BOOLEAN / DICT
 * @param width        列宽提示
 * @param orderNum     排序
 * @param dateFormat   日期格式
 * @param numberFormat 数字格式提示
 * @param dictType     字典类型
 * @param maskType     脱敏类型；非空则必须脱敏成功
 * @param longText     按长整型文本写出
 * @author lvpb
 * @since 2026-12-02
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
        boolean longText) {

    /** 文本 */
    public static final String TYPE_TEXT = "TEXT";
    /** 数字 */
    public static final String TYPE_NUMBER = "NUMBER";
    /** 日期 */
    public static final String TYPE_DATE = "DATE";
    /** 布尔 */
    public static final String TYPE_BOOLEAN = "BOOLEAN";
    /** 字典（导入接受标签或存储值，交给 handler 的是存储值；导出写成标签） */
    public static final String TYPE_DICT = "DICT";

    /**
     * 文本列。
     *
     * @param fieldName  字段名
     * @param columnName 表头名
     * @return 列定义
     */
    public static ExcelColumnDefinition text(String fieldName, String columnName) {
        return of(fieldName, columnName, TYPE_TEXT);
    }

    /**
     * 长整型文本列。
     *
     * @param fieldName  字段名
     * @param columnName 表头名
     * @return 列定义
     */
    public static ExcelColumnDefinition longText(String fieldName, String columnName) {
        return new ExcelColumnDefinition(fieldName, columnName, TYPE_TEXT, 20, 0,
                null, null, null, null, true);
    }

    /**
     * 字典列。
     *
     * @param fieldName  字段名
     * @param columnName 表头名
     * @param dictType   字典类型
     * @return 列定义
     */
    public static ExcelColumnDefinition dict(String fieldName, String columnName, String dictType) {
        return new ExcelColumnDefinition(fieldName, columnName, TYPE_DICT, 20, 0,
                null, null, dictType, null, false);
    }

    /**
     * 带脱敏类型的文本列。
     *
     * @param fieldName  字段名
     * @param columnName 表头名
     * @param maskType   脱敏类型
     * @return 列定义
     */
    public static ExcelColumnDefinition masked(String fieldName, String columnName, String maskType) {
        return new ExcelColumnDefinition(fieldName, columnName, TYPE_TEXT, 20, 0,
                null, null, null, maskType, false);
    }

    /**
     * 指定类型的列（宽度 20、顺序 0、非长整型）。
     *
     * @param fieldName  字段名
     * @param columnName 表头名
     * @param columnType 列类型
     * @return 列定义
     */
    public static ExcelColumnDefinition of(String fieldName, String columnName, String columnType) {
        return new ExcelColumnDefinition(fieldName, columnName, columnType, 20, 0,
                null, null, null, null, false);
    }
}
