package com.lvpb.scorpio.framework.auth.session;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Session / Map 属性值类型门闩：缺省为 {@code null}；有值但类型不对则失败。
 *
 * <p>{@code Long} 字段允许 {@link Number}（反序列化可能是 Integer）。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class AttrValues {

    private AttrValues() {
    }

    /**
     * 解析为 {@link Long}。
     *
     * @param value 原始值；{@code null} 返回 {@code null}
     * @param key   属性键（仅用于异常文案）
     * @return Long；缺省为 {@code null}
     */
    @Nullable
    public static Long asLong(@Nullable Object value, @NonNull String key) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw typeMismatch(key, Number.class, value);
    }

    /**
     * 解析为非空白 {@link String}。
     *
     * @param value 原始值；{@code null} 或空白返回 {@code null}
     * @param key   属性键（仅用于异常文案）
     * @return 去空白后的字符串；缺省为 {@code null}
     */
    @Nullable
    public static String asString(@Nullable Object value, @NonNull String key) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        if (value instanceof String text) {
            String trimmed = StrUtil.trim(text);
            return StrUtil.isBlank(trimmed) ? null : trimmed;
        }
        throw typeMismatch(key, String.class, value);
    }

    /**
     * 解析为 {@code boolean}；缺省为 {@code false}。
     *
     * @param value 原始值；{@code null} 视为 {@code false}
     * @param key   属性键（仅用于异常文案）
     * @return 布尔值
     */
    public static boolean asBoolean(@Nullable Object value, @NonNull String key) {
        if (ObjectUtil.isNull(value)) {
            return false;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        throw typeMismatch(key, Boolean.class, value);
    }

    private static IllegalStateException typeMismatch(
            @NonNull String key, @NonNull Class<?> expected, @NonNull Object actual) {
        return new IllegalStateException(
                "attr[" + key + "] 期望 " + expected.getSimpleName()
                        + "，实际 " + actual.getClass().getName() + ": " + actual);
    }
}
