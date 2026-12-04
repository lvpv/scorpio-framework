package com.lvpb.scorpio.framework.core.exception;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Sa-Token {@code NotLoginException} 场景值 → 协议码 / 文案（零依赖 sa-token）。
 *
 * <p>数值与官方
 * <a href="https://sa-token.com/fun/not-login-scene.html">未登录场景值</a>一致，
 * 供 auth Advice 与 web Filter 共用，避免两边分叉。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class NotLoginTypeCodes {

    /** 未能读取到有效 token */
    public static final String NOT_TOKEN = "-1";
    /** token 无效 */
    public static final String INVALID_TOKEN = "-2";
    /** token 已过期 */
    public static final String TOKEN_TIMEOUT = "-3";
    /** 已被顶下线 */
    public static final String BE_REPLACED = "-4";
    /** 已被踢下线 */
    public static final String KICK_OUT = "-5";
    /** 已被冻结 */
    public static final String TOKEN_FREEZE = "-6";
    /** 未按前缀提交 */
    public static final String NO_PREFIX = "-7";

    private NotLoginTypeCodes() {
    }

    /**
     * @param type 场景值（{@code NotLoginException#getType()}）
     * @return 协议异常码
     */
    public static @NonNull ExceptionCode codeOf(@Nullable String type) {
        if (INVALID_TOKEN.equals(type) || NO_PREFIX.equals(type)) {
            return CoreExceptionCode.TOKEN_INVALID;
        }
        if (TOKEN_TIMEOUT.equals(type)) {
            return CoreExceptionCode.TOKEN_EXPIRED;
        }
        return CoreExceptionCode.UNAUTHORIZED;
    }

    /**
     * @param type 场景值
     * @return 官方推荐文案
     */
    public static @NonNull String messageOf(@Nullable String type) {
        if (NOT_TOKEN.equals(type)) {
            return "未能读取到有效 token";
        }
        if (INVALID_TOKEN.equals(type)) {
            return "token 无效";
        }
        if (TOKEN_TIMEOUT.equals(type)) {
            return "token 已过期";
        }
        if (BE_REPLACED.equals(type)) {
            return "token 已被顶下线";
        }
        if (KICK_OUT.equals(type)) {
            return "token 已被踢下线";
        }
        if (TOKEN_FREEZE.equals(type)) {
            return "token 已被冻结";
        }
        if (NO_PREFIX.equals(type)) {
            return "未按照指定前缀提交 token";
        }
        return "当前会话未登录";
    }
}
