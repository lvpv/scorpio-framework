package com.lvpb.scorpio.framework.excel.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * excel 机制失败原因（非对外 11 位码——配置/任务/流式校验）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum ExcelReason implements FrameworkReason {

    /** Excel 配置不存在 */
    EXCEL_CONFIG_NOT_FOUND("Excel 配置不存在"),
    /** Excel 数据源未注册 */
    EXCEL_DATA_SOURCE_NOT_FOUND("Excel 数据源未注册"),
    /** Excel 导入处理器未注册 */
    EXCEL_IMPORT_HANDLER_NOT_FOUND("Excel 导入处理器未注册"),
    /** 导入文件表头与模板不符 */
    EXCEL_HEADER_MISMATCH("导入文件表头与模板不符"),
    /** 导入行数超过上限 */
    EXCEL_ROW_LIMIT_EXCEEDED("导入行数超过上限"),
    /** 导出行数超过上限 */
    EXCEL_EXPORT_ROW_LIMIT_EXCEEDED("导出行数超过上限"),
    /** 同步导出超过阈值——请开启任务能力（scorpio.excel.task-enabled）或调大阈值 */
    EXCEL_SYNC_EXPORT_LIMIT("同步导出超过阈值——请开启任务能力（scorpio.excel.task-enabled）或调大阈值"),
    /** 任务不存在或无权访问 */
    EXCEL_TASK_NOT_FOUND("任务不存在或无权访问"),
    /** 仅支持 Excel 文件（xlsx/xls） */
    EXCEL_FILE_TYPE_INVALID("仅支持 Excel 文件（xlsx/xls）"),
    /** 导入数据校验失败 */
    EXCEL_ROW_INVALID("导入数据校验失败"),
    /** 治理能力（脱敏/字段权限）需持久化支撑——请由能力中心提供实现（CenterExcelConfigStore/CenterExcelColumnStore）或注册自定义 Store Bean，或关闭对应开关 */
    EXCEL_CONFIG_STORE_REQUIRED("治理能力（脱敏/字段权限）需持久化支撑——请由能力中心提供实现（CenterExcelConfigStore/CenterExcelColumnStore）或注册自定义 Store Bean，或关闭对应开关"),
    /** 任务能力需持久化支撑——请由能力中心提供实现（CenterExcelTaskStore）或注册自定义 Store Bean，或关闭 scorpio.excel.task-enabled */
    EXCEL_TASK_STORE_REQUIRED("任务能力需持久化支撑——请由能力中心提供实现（CenterExcelTaskStore）或注册自定义 Store Bean，或关闭 scorpio.excel.task-enabled");

    private final String message;

    ExcelReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "excel";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
