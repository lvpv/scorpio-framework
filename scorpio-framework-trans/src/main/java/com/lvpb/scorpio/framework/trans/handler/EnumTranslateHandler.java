package com.lvpb.scorpio.framework.trans.handler;

import cn.hutool.core.util.ObjectUtil;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 枚举翻译内建 handler（33 号 Q3——不设 SPI：无外部数据源不存在第二实现，
 * 引擎单实现不 SPI 既定判据第四次）。
 *
 * <p><b>label 取值约定</b>（约定优于配置——业务枚举把展示文案写进枚举类自身）：
 * 优先取名为 {@code label}/{@code desc}/{@code text} 的 String 实例字段
 * （反射缓存同 Class 只解析一次），无匹配字段用 {@code name()}。</p>
 *
 * <p><b>链路特性</b>：本地反射零外部依赖——不进批查不进缓存（扫描期直译，
 * TranslationService 内联调用）。</p>
 *
 * @author lvpb
 */
public final class EnumTranslateHandler {

    /**
     * label 字段候选名（优先级序——业务枚举的展示文案惯例命名）
     */
    private static final String[] LABEL_FIELD_CANDIDATES = {"label", "desc", "text"};

    /**
     * label 字段反射缓存（Class → 候选字段；empty=无匹配字段用 name()）
     */
    private static final Map<Class<?>, Optional<Field>> LABEL_FIELD_CACHE =
            new ConcurrentHashMap<>();

    private EnumTranslateHandler() {
    }

    /**
     * 枚举值取标签（label/desc/text 实例字段 → 无则 name()）。
     *
     * @param value 枚举值
     * @return 标签（永非 null——name() 兜底）
     */
    public static String labelOf(Enum<?> value) {
        Field labelField = LABEL_FIELD_CACHE
                .computeIfAbsent(value.getDeclaringClass(), EnumTranslateHandler::findLabelField)
                .orElse(null);
        if (ObjectUtil.isNull(labelField)) {
            return value.name();
        }
        try {
            Object label = labelField.get(value);
            return ObjectUtil.isNull(label) ? value.name() : String.valueOf(label);
        } catch (IllegalAccessException e) {
            // setAccessible 已在 findLabelField 做过——理论不可达；兜底 name()
            return value.name();
        }
    }

    /**
     * 任意值的枚举标签便捷形态（枚举链路的归一化入口——Enum 实例直译，
     * 非 Enum 值 toString）。
     *
     * @param value 值（Enum 或其他）
     * @return 标签
     */
    public static String labelOfValue(Object value) {
        if (value instanceof Enum<?> enumValue) {
            return labelOf(enumValue);
        }
        return String.valueOf(value);
    }

    private static Optional<Field> findLabelField(Class<?> enumClass) {
        for (String candidate : LABEL_FIELD_CANDIDATES) {
            try {
                Field field = enumClass.getDeclaredField(candidate);
                if (field.getType() == String.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return Optional.of(field);
                }
            } catch (NoSuchFieldException ignored) {
                // 尝试下一候选
            }
        }
        return Optional.empty();
    }
}
