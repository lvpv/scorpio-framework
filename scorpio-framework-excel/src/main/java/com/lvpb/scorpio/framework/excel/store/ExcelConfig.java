package com.lvpb.scorpio.framework.excel.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * Excel 配置（32 号 Q9——注册键锚的业务面，config_type 三态 IMPORT/EXPORT/BOTH）。
 *
 * <p><b>装配条件</b>（Q1）：本配置表随 mask/permission 任一治理件开启而装配
 * （A 场景零表零负担）；注册式动态导出同样依赖本表（Q3 裁决 A 场景不可用项）。</p>
 *
 * @param id                 自增主键
 * @param tenantId           租户
 * @param configKey          注册键（业务引用锚——租户内唯一）
 * @param configName         配置名（管理面展示）
 * @param configType         类型（IMPORT/EXPORT/BOTH）
 * @param sourceCode         导出数据源 code（ExcelDataSource.code——EXPORT 用）
 * @param importHandlerCode  导入处理器 code（ExcelImportHandler.code——IMPORT 用）
 * @param sheetName          sheet 名（null 用缺省）
 * @param fileName           导出文件名/模板名（null 用 configKey）
 * @param maxRows            行数上限覆盖（null=用模块缺省 max-import-rows）
 * @param enabled            启用（0=停用——findByKey 不可见）
 * @param remark             备注
 * @param createTime         创建时间
 * @param updateTime         更新时间
 * @author lvpb
 */
public record ExcelConfig(
        Long id,
        Long tenantId,
        String configKey,
        String configName,
        String configType,
        @Nullable String sourceCode,
        @Nullable String importHandlerCode,
        @Nullable String sheetName,
        @Nullable String fileName,
        @Nullable Integer maxRows,
        boolean enabled,
        @Nullable String remark,
        LocalDateTime createTime,
        LocalDateTime updateTime) {

    /**
     * 配置类型常量（Q9）。
     */
    public static final String TYPE_IMPORT = "IMPORT";
    public static final String TYPE_EXPORT = "EXPORT";
    public static final String TYPE_BOTH = "BOTH";
}
