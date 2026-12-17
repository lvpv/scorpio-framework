package com.lvpb.scorpio.framework.excel.spi;

/**
 * 导入行级错误（错误报告的一条记录）。
 *
 * @param rowIndex 全局行号
 * @param fieldName 字段名（行级错误的定位；行级无字段为 null）
 * @param message   错误原因（用户可读——不含敏感原文）
 * @author lvpb
 * @since 2026-12-02
 */
public record ExcelRowError(int rowIndex, String fieldName, String message) {
}
