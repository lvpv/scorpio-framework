package com.lvpb.scorpio.framework.excel.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * excel 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum ExcelReason implements FrameworkReason {

    /** 数据源 code 未注册 */
    EXCEL_DATA_SOURCE_NOT_FOUND("Excel 数据源未注册"),
    /** 导入处理器 code 未注册 */
    EXCEL_IMPORT_HANDLER_NOT_FOUND("Excel 导入处理器未注册"),
    /** 表头与列定义无法按列名对齐 */
    EXCEL_HEADER_MISMATCH("导入文件表头与列定义不符"),
    /** 导入行数超过 scorpio.excel.max-import-rows */
    EXCEL_ROW_LIMIT_EXCEEDED("导入行数超过上限——请调大 scorpio.excel.max-import-rows，或改用 profile=task"),
    /** 导出行数超过 scorpio.excel.max-export-rows */
    EXCEL_EXPORT_ROW_LIMIT_EXCEEDED("导出行数超过上限——请调大 scorpio.excel.max-export-rows"),
    /** 同步写出超过 scorpio.excel.sync-export-row-threshold */
    EXCEL_SYNC_EXPORT_LIMIT("同步导出超过阈值——请调大 scorpio.excel.sync-export-row-threshold，或改用 profile=task"),
    /** 任务不存在，或租户/用户不匹配 */
    EXCEL_TASK_NOT_FOUND("任务不存在或无权访问"),
    /** 文件类型不是 xlsx/xls */
    EXCEL_FILE_TYPE_INVALID("仅支持 Excel 文件（xlsx/xls）"),
    /** 行级校验失败（汇总原因；明细在错误行） */
    EXCEL_ROW_INVALID("导入数据校验失败"),
    /** profile=task 但没有 ExcelTaskStore */
    EXCEL_TASK_STORE_REQUIRED("profile=task 需要 ExcelTaskStore"),
    /** profile=task 但通道不能承接任务产物 */
    EXCEL_FILE_CHANNEL_REQUIRED("profile=task 需要可读写产物的 ExcelFileChannel"),
    /** file 在场但 profile 不是 library/ops */
    EXCEL_FILE_PROFILE_REQUIRED("profile=task 要求 scorpio.file.profile=library 或 ops"),
    /** 已删除的配置键 */
    EXCEL_LEGACY_KEY_FORBIDDEN(
            "禁止 scorpio.excel.mask-enabled / permission-enabled / batch-import-enabled / simple-mode / endpoint-enabled，请改用 profile"),
    /** profile 不是 sync 或 task */
    EXCEL_PROFILE_INVALID("scorpio.excel.profile 仅支持 sync 或 task"),
    /** 列有 maskType 但脱敏服务不可用或脱敏失败 */
    EXCEL_MASK_REQUIRED("列配置了 maskType，但脱敏服务不可用，已拒绝明文导出"),
    /** ExcelImportHandler.code 重复或为空 */
    EXCEL_DUPLICATE_HANDLER("ExcelImportHandler.code 重复"),
    /** ExcelDataSource.code 重复或为空 */
    EXCEL_DUPLICATE_DATA_SOURCE("ExcelDataSource.code 重复"),
    /** 任务未携带列快照 */
    EXCEL_COLUMN_SNAPSHOT_REQUIRED("任务缺少列快照"),
    /** 调用方未给出列 */
    EXCEL_COLUMNS_REQUIRED("导出或导入缺少列定义"),
    /** 流或临时文件失败 */
    EXCEL_IO_FAILED("Excel 读写失败"),
    /** 未知列策略等配置非法 */
    EXCEL_CONFIG_INVALID("scorpio.excel 配置无效");

    private final String message;

    ExcelReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "excel";
    }

    /**
     * 返回原因码。
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回默认说明。
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
