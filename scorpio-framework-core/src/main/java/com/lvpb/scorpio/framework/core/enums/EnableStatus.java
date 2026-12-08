package com.lvpb.scorpio.framework.core.enums;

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
     * 落库码的字符串形态（迁移期：列仍为 VARCHAR 时可写 {@code "1"}/{@code "0"}）。
     *
     * <p>新代码优先 {@link #getValue()}（列类型为数值时）。</p>
     *
     * @return {@code "1"} 或 {@code "0"}
     */
    public String code() {
        return String.valueOf(value);
    }

    /**
     * 按落库数字解析；{@code null} 或未知按启用。
     *
     * @param value 数字码
     * @return 枚举
     */
    public static EnableStatus fromValue(@Nullable Integer value) {
        if (value == null) {
            return ENABLED;
        }
        for (EnableStatus status : values()) {
            if (status.value == value) {
                return status;
            }
        }
        return ENABLED;
    }

    /**
     * 按落库字符串解析。约定仅 {@code "1"}/{@code "0"}；未知按启用。
     *
     * <p>列仍为 VARCHAR 时用本方法；数值列用 {@link #fromValue(Integer)}。
     * 旧值 {@code ENABLED}/{@code DISABLED} 仅作只读兼容，禁止再写入。</p>
     *
     * @param code 状态码
     * @return 枚举
     */
    public static EnableStatus fromCode(@Nullable String code) {
        if (code == null || code.isBlank()) {
            return ENABLED;
        }
        String trimmed = code.trim();
        if ("0".equals(trimmed) || "1".equals(trimmed)) {
            return fromValue(Integer.valueOf(trimmed));
        }
        for (EnableStatus status : values()) {
            if (status.name().equalsIgnoreCase(trimmed)) {
                return status;
            }
        }
        return ENABLED;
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
