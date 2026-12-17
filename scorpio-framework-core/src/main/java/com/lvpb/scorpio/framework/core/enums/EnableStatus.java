package com.lvpb.scorpio.framework.core.enums;

import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * 全局启用/停用状态（语义统一；含义非启停的字段勿用）。
 *
 * <p>落库约定：{@code 1}=启用，{@code 0}=停用。{@link #label} 供展示/翻译直接使用。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Getter
public enum EnableStatus {

    /** 启用 */
    ENABLED(1, "启用"),

    /** 停用 */
    DISABLED(0, "停用");

    /**
     * 落库数字值
     */
    private final int value;

    /**
     * 中文含义（翻译/展示）
     */
    private final String label;

    EnableStatus(int value, String label) {
        this.value = value;
        this.label = label;
    }

    /**
     * 落库码的字符串形态（VARCHAR 列写 {@code "1"}/{@code "0"}）。
     *
     * <p>数值列优先 {@link #getValue()}。</p>
     *
     * @return {@code "1"} 或 {@code "0"}
     */
    public String code() {
        return String.valueOf(value);
    }

    /**
     * 按落库数字解析；{@code null} 按启用。仅接受 {@code 0}/{@code 1}。
     *
     * @param value 数字码
     * @return 枚举
     */
    public static EnableStatus fromValue(@Nullable Integer value) {
        if (Objects.isNull(value)) {
            return ENABLED;
        }
        for (EnableStatus status : values()) {
            if (status.value == value) {
                return status;
            }
        }
        throw new IllegalArgumentException("非法启用状态: " + value + "（仅允许 0/1）");
    }

    /**
     * 按落库字符串解析。仅接受 {@code "0"}/{@code "1"}；空白按启用。
     *
     * @param code 状态码
     * @return 枚举
     */
    public static EnableStatus fromCode(@Nullable String code) {
        if (Objects.isNull(code) || code.isBlank()) {
            return ENABLED;
        }
        String trimmed = code.trim();
        if ("0".equals(trimmed) || "1".equals(trimmed)) {
            return fromValue(Integer.valueOf(trimmed));
        }
        throw new IllegalArgumentException("非法启用状态: " + code + "（仅允许 \"0\"/\"1\"）");
    }

    /**
     * @return 是否启用
     */
    public boolean isEnabled() {
        return this == ENABLED;
    }

    /**
     * @return 是否停用
     */
    public boolean isDisabled() {
        return this == DISABLED;
    }
}
