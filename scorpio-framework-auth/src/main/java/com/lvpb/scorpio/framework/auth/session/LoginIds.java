package com.lvpb.scorpio.framework.auth.session;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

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
     *
     * @param loginId 登录标识
     * @return 数值
     */
    @Nullable
    public static Long parseUserId(@Nullable Object loginId) {
        if (Objects.isNull(loginId)) {
            return null;
        }
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        String raw = String.valueOf(loginId);
        if ((!StringUtils.hasText(raw))) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
