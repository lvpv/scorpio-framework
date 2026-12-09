package com.lvpb.scorpio.framework.auth.session;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * loginId ↔ userId（loginId 仅为 userId，不含租户）。
 *
 * <p>auth / oauth / 业务模块统一用本类解析，禁止再写局部 {@code userIdOf} / {@code parseUserId}。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class LoginIds {

    private LoginIds() {
    }

    /**
     * 解析 loginId 为 userId；空或非法返回 {@code null}（勿用 0 当失败哨兵）。
     */
    @Nullable
    public static Long parseUserId(@Nullable Object loginId) {
        if (ObjectUtil.isNull(loginId)) {
            return null;
        }
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        String raw = String.valueOf(loginId);
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
