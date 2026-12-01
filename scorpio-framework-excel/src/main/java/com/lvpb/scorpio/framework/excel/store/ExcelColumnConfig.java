package com.lvpb.scorpio.framework.excel.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * Excel 列配置（32 号 Q9——列模型的持久化形态，与 ExcelColumnDefinition/
 * ExcelImportRule 两模型三用途合成：导出列/校验规则/模板属性）。
 *
 * <p><b>三用途同源</b>：导出列（columnName/columnType/width/format/dict/mask/
 * permission——映射 ExcelColumnDefinition）；校验规则（required/regex/
 * min-maxLength——映射 ExcelImportRule）；模板属性（example/description——
 * 模板生成器直取）。列定义的展示语义与校验语义在持久层合一行、运行层拆两模
 * （各取所需——不 forcing 消费方全量感知）。</p>
 *
 * @param id            自增主键
 * @param tenantId      租户
 * @param configId      所属配置 id（scorpio_excel_config.id）
 * @param fieldName     字段名（行数据 key——与 SPI 模型对齐）
 * @param columnName    列名（表头显示）
 * @param columnType    列类型（TEXT/NUMBER/DATE/BOOLEAN/DICT/IMAGE）
 * @param orderNum      列序（升序）
 * @param width         列宽
 * @param dateFormat    日期格式
 * @param numberFormat  数字格式
 * @param dictType      字典类型（ExcelDictProvider）
 * @param maskType      脱敏类型（Q7——mask-enabled 开启生效）
 * @param permissionCode 字段权限码（Q7——permission-enabled 开启生效）
 * @param required      必填（Q8 校验层 3+模板标记）
 * @param regex         正则（Q8 校验层 4）
 * @param minLength     最小长度（Q8 校验层 7——0 不限）
 * @param maxLength     最大长度（Q8 校验层 7——0 不限）
 * @param exampleValue  示例值（Q8 模板件 2）
 * @param description   字段说明（Q8 模板件 3）
 * @param createTime    创建时间
 * @param updateTime    更新时间
 * @author lvpb
 */
public record ExcelColumnConfig(
        Long id,
        Long tenantId,
        Long configId,
        String fieldName,
        String columnName,
        String columnType,
        int orderNum,
        int width,
        @Nullable String dateFormat,
        @Nullable String numberFormat,
        @Nullable String dictType,
        @Nullable String maskType,
        @Nullable String permissionCode,
        boolean required,
        @Nullable String regex,
        int minLength,
        int maxLength,
        @Nullable String exampleValue,
        @Nullable String description,
        LocalDateTime createTime,
        LocalDateTime updateTime) {
}
