package com.lvpb.scorpio.framework.excel.engine;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 单元格格式化器（32 号 Q7——脱敏/字典翻译/日期格式的统一出口）。
 *
 * <p><b>治理件开关联动</b>（Q1）：mask-enabled 开启才脱敏（列 maskType 经 crypto
 * DesensitizeService[评审 P1-2 修正：复用不自建]）；字典翻译经 ExcelDictProvider
 * （无注册降级原值）。</p>
 *
 * @author lvpb
 */
public class ExcelCellFormatter {

    private final ScorpioExcelProperties properties;
    private final @Nullable DesensitizeService desensitizeService;
    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * 构造注入。
     *
     * @param properties         配置面（三开关）
     * @param desensitizeService crypto 脱敏（可空——crypto 缺席降级原值）
     * @param dictProvider       字典提供者（可空——无注册降级原值）
     */
    public ExcelCellFormatter(ScorpioExcelProperties properties,
                              @Nullable DesensitizeService desensitizeService,
                              @Nullable ExcelDictProvider dictProvider) {
        this.properties = properties;
        this.desensitizeService = desensitizeService;
        this.dictProvider = dictProvider;
    }

    /**
     * 格式化单元格值（导出链每行每列一调——顺序：脱敏→字典翻译→日期格式→类型默认）。
     *
     * @param column 列定义
     * @param value  原值
     * @return 格式化值（null 安全——空单元格）
     */
    public @Nullable Object format(ExcelColumnDefinition column, @Nullable Object value) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        // ① 脱敏（mask-enabled 开启且列有 maskType——经 crypto 规则）
        if (properties.isMaskEnabled() && StrUtil.isNotBlank(column.maskType())
                && ObjectUtil.isNotNull(desensitizeService) && value instanceof String text) {
            value = desensitizeService.desensitize(column.maskType(), text);
        }
        // ② 字典翻译（DICT 列值→标签）
        if (ExcelColumnDefinition.TYPE_DICT.equals(column.columnType())
                && StrUtil.isNotBlank(column.dictType()) && ObjectUtil.isNotNull(dictProvider)) {
            value = dictProvider.toLabel(column.dictType(), String.valueOf(value));
        }
        // ③ 日期格式（LocalDateTime 按列格式）
        if (value instanceof LocalDateTime dateTime) {
            String pattern = StrUtil.blankToDefault(column.dateFormat(), "yyyy-MM-dd HH:mm:ss");
            return dateTime.format(DateTimeFormatter.ofPattern(pattern));
        }
        return value;
    }

    /**
     * 权限裁决（permission-enabled 开启且列有权限码——权限码集合由调用方从用户上下文解析传入）。
     *
     * @param column             列定义
     * @param userPermissionCodes 用户持有的权限码集（null=未开权限校验直通）
     * @return true 可导出；false 权限不足跳过此列
     */
    public boolean canExport(ExcelColumnDefinition column, @Nullable Set<String> userPermissionCodes) {
        if (!properties.isPermissionEnabled() || StrUtil.isBlank(column.permissionCode())) {
            return true;
        }
        if (ObjectUtil.isNull(userPermissionCodes)) {
            return false;  // 开了校验但拿不到权限集——fail-closed
        }
        return userPermissionCodes.contains(column.permissionCode());
    }
}
