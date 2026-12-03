package com.lvpb.scorpio.framework.core.enums;

import org.jspecify.annotations.Nullable;

/**
 * 权限资源类型（API / 菜单 / 按钮）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum PermissionType {

    /** 接口 */
    API,

    /** 菜单 */
    MENU,

    /** 按钮 */
    BUTTON;

    /**
     * @return 落库字符串
     */
    public String code() {
        return name();
    }

    /**
     * 解析；空则默认 API。
     *
     * @param code 类型码
     * @return 枚举
     */
    public static PermissionType fromCode(@Nullable String code) {
        if (code == null || code.isBlank()) {
            return API;
        }
        String trimmed = code.trim();
        for (PermissionType value : values()) {
            if (value.name().equalsIgnoreCase(trimmed)) {
                return value;
            }
        }
        return API;
    }
}
