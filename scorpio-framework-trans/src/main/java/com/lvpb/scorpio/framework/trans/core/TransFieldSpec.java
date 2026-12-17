package com.lvpb.scorpio.framework.trans.core;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@link TranslationService#translateRows} 的列规格。来源四选一：
 * {@code dictType}、{@code nameType}、{@code enumClass}、{@code inlineLabels}。
 *
 * <p>{@code inlineLabels} 不进入缓存，也不参与字典失效。</p>
 *
 * @param source        行里的源键
 * @param target        回填键；空则按注解同一规则推导
 * @param dictType      字典类型
 * @param nameType      展示名类型
 * @param enumClass     枚举类
 * @param inlineLabels  值到标签；非 null 即选中该来源
 * @param joinSeparator 多值分隔符；空表示单值
 * @param maskType      脱敏类型；非空则脱敏必须成功
 * @author lvpb
 * @since 2026-12-17
 */
public record TransFieldSpec(
        String source,
        String target,
        @Nullable String dictType,
        @Nullable String nameType,
        @Nullable Class<? extends Enum<?>> enumClass,
        @Nullable Map<String, String> inlineLabels,
        String joinSeparator,
        String maskType) {

    /**
     * 校验四选一，并在目标键为空时推导。
     */
    public TransFieldSpec {
        if (!StringUtils.hasText(source)) {
            throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT, "翻译规格缺少源字段");
        }
        int sources = 0;
        if (hasText(dictType)) {
            sources++;
        }
        if (hasText(nameType)) {
            sources++;
        }
        if (Objects.nonNull(enumClass)) {
            sources++;
        }
        if (Objects.nonNull(inlineLabels)) {
            sources++;
        }
        if (sources != 1) {
            throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT,
                    "翻译规格来源必须四选一：dictType、nameType、enumClass、inlineLabels");
        }
        if (Objects.nonNull(enumClass) && !enumClass.isEnum()) {
            throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT, "enumClass 不是枚举");
        }
        if (!StringUtils.hasText(target)) {
            target = TransFieldMetaResolver.deriveTarget(source);
        }
        if (Objects.isNull(joinSeparator)) {
            joinSeparator = "";
        }
        if (Objects.isNull(maskType)) {
            maskType = "";
        }
        if (Objects.nonNull(inlineLabels)) {
            Map<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : inlineLabels.entrySet()) {
                if (Objects.isNull(entry.getKey())) {
                    throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT, "inlineLabels 含空键");
                }
                copy.put(entry.getKey(), entry.getValue());
            }
            inlineLabels = Collections.unmodifiableMap(copy);
        }
    }

    /**
     * @param source   源键
     * @param target   目标键
     * @param dictType 字典类型
     * @return 字典列规格
     */
    public static TransFieldSpec dict(String source, String target, String dictType) {
        return new TransFieldSpec(source, target, dictType, null, null, null, "", "");
    }

    /**
     * @param source   源键
     * @param target   目标键
     * @param nameType 展示名类型
     * @return 展示名列规格
     */
    public static TransFieldSpec name(String source, String target, String nameType) {
        return new TransFieldSpec(source, target, null, nameType, null, null, "", "");
    }

    /**
     * @param source    源键
     * @param target    目标键
     * @param enumClass 枚举类
     * @return 枚举列规格
     */
    public static TransFieldSpec ofEnum(String source, String target, Class<? extends Enum<?>> enumClass) {
        return new TransFieldSpec(source, target, null, null, enumClass, null, "", "");
    }

    /**
     * @param source 源键
     * @param target 目标键
     * @param labels 值到标签
     * @return 行内标签规格
     */
    public static TransFieldSpec inline(String source, String target, Map<String, String> labels) {
        return new TransFieldSpec(source, target, null, null, null, labels, "", "");
    }

    /**
     * @param maskType 脱敏类型
     * @return 带脱敏类型的规格
     */
    public TransFieldSpec withMask(String maskType) {
        return new TransFieldSpec(source, target, dictType, nameType, enumClass, inlineLabels, joinSeparator, maskType);
    }

    private static boolean hasText(@Nullable String text) {
        return Objects.nonNull(text) && !text.isEmpty();
    }
}
