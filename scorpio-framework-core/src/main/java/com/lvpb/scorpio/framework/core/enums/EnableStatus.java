package com.lvpb.scorpio.framework.core.enums;

import org.jspecify.annotations.Nullable;

/**
 * 通用启用/停用状态（落库字符串与枚举名一致：ENABLED / DISABLED）。
 *
 * <p>用户、角色、组织、权限、客户端等业务表共用，避免各域散落字面量。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum EnableStatus {

    /** 启用 */
    ENABLED,

    /** 停用 */
    DISABLED;

    /**
     * @return 落库 / 协议用字符串
     */
    public String code() {
        return name();
    }

    /**
     * 解析状态；空或未知按启用处理（与 AuthUser null=启用一致）。
     *
     * @param code 状态码
     * @return 枚举
     */
    public static EnableStatus fromCode(@Nullable String code) {
        if (code == null || code.isBlank()) {
            return ENABLED;
        }
        String trimmed = code.trim();
        for (EnableStatus value : values()) {
            if (value.name().equalsIgnoreCase(trimmed)) {
                return value;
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
