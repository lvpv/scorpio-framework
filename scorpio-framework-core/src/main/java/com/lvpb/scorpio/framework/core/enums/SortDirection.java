package com.lvpb.scorpio.framework.core.enums;

import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * 排序方向（与前端 / 协议入参码一致）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public enum SortDirection {

    /** 升序 */
    ASC("ASC"),

    /** 降序 */
    DESC("DESC");

    /**
     * 协议 / 入参码（与枚举名相同，比较参数时用 {@link #getCode()}）
     */
    private final String code;

    SortDirection(String code) {
        this.code = code;
    }

    /**
     * 解析入参；空或未知默认 {@link #ASC}。
     *
     * @param code 前端 / 协议传入的方向码
     * @return 枚举
     */
    public static SortDirection fromCode(@Nullable String code) {
        if (Objects.isNull(code) || code.isBlank()) {
            return ASC;
        }
        String trimmed = code.trim();
        for (SortDirection value : values()) {
            if (value.code.equalsIgnoreCase(trimmed)) {
                return value;
            }
        }
        return ASC;
    }

    /**
     * 是否与入参码相等（忽略大小写）。
     *
     * @param code 入参
     * @return 匹配返回 true
     */
    public boolean matches(@Nullable String code) {
        return Objects.nonNull(code) && this.code.equalsIgnoreCase(code.trim());
    }
}
