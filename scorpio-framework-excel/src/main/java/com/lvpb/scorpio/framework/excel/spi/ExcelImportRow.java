package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;

/**
 * 导入行（流式读取的一行数据+行号）。
 *
 * @param rowIndex 全局行号（1 起含表头偏移——错误报告与修剪重传的锚）
 * @param data     行数据（key=字段名 value=单元格原始值——校验通过的有效行）
 * @author lvpb
 * @since 2026-12-02
 */
public record ExcelImportRow(int rowIndex, Map<String, Object> data) {

    /**
     * 取字符串值。
     *
     * @param fieldName 字段名
     * @return 值；缺失 null
     */
    public @Nullable String getString(String fieldName) {
        Object value = data.get(fieldName);
        return Objects.isNull(value) ? null : String.valueOf(value);
    }
}
