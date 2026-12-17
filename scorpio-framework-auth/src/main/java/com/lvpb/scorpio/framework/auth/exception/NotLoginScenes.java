package com.lvpb.scorpio.framework.auth.exception;

import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import com.lvpb.scorpio.framework.core.exception.NotLoginTypeCodes;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 未登录场景映射（委托 {@link NotLoginTypeCodes}，与 web Filter 同源）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class NotLoginScenes {

    private NotLoginScenes() {
    }

    /**
     * 按编码解析。
     *
     * @param type 类型
     * @return 结果
     */
    public static @NonNull ExceptionCode codeOf(@Nullable String type) {
        return NotLoginTypeCodes.codeOf(type);
    }

    /**
     * 按消息解析场景。
     *
     * @param type 类型
     * @return 文本
     */
    public static @NonNull String messageOf(@Nullable String type) {
        return NotLoginTypeCodes.messageOf(type);
    }
}
