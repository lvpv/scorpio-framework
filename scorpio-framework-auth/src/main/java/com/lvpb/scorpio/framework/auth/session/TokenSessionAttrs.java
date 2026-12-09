package com.lvpb.scorpio.framework.auth.session;

import cn.dev33.satoken.session.SaSession;
import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * TokenSession 按 {@link SessionKeys} 约定读写；取值门闩见 {@link AttrValues}。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class TokenSessionAttrs {

    private TokenSessionAttrs() {
    }

    /**
     * 读取用户 ID。
     *
     * @param session TokenSession；{@code null} 返回 {@code null}
     * @return userId
     */
    @Nullable
    public static Long userId(@Nullable SaSession session) {
        return AttrValues.asLong(get(session, SessionKeys.USER_ID), SessionKeys.USER_ID);
    }

    /**
     * 读取租户 ID。
     *
     * @param session TokenSession；{@code null} 返回 {@code null}
     * @return tenantId
     */
    @Nullable
    public static Long tenantId(@Nullable SaSession session) {
        return AttrValues.asLong(get(session, SessionKeys.TENANT_ID), SessionKeys.TENANT_ID);
    }

    /**
     * 读取登录名。
     *
     * @param session TokenSession；{@code null} 返回 {@code null}
     * @return username
     */
    @Nullable
    public static String username(@Nullable SaSession session) {
        return AttrValues.asString(get(session, SessionKeys.USERNAME), SessionKeys.USERNAME);
    }

    /**
     * 读取客户端 ID。
     *
     * @param session TokenSession；{@code null} 返回 {@code null}
     * @return clientId
     */
    @Nullable
    public static String clientId(@Nullable SaSession session) {
        return AttrValues.asString(get(session, SessionKeys.CLIENT_ID), SessionKeys.CLIENT_ID);
    }

    /**
     * 读取绑定的 refresh_token。
     *
     * @param session TokenSession；{@code null} 返回 {@code null}
     * @return refreshToken
     */
    @Nullable
    public static String refreshToken(@Nullable SaSession session) {
        return AttrValues.asString(get(session, SessionKeys.REFRESH_TOKEN), SessionKeys.REFRESH_TOKEN);
    }

    /**
     * 读取记住我标记；缺省为 {@code false}。
     *
     * @param session TokenSession；{@code null} 视为 {@code false}
     * @return rememberMe
     */
    public static boolean rememberMe(@Nullable SaSession session) {
        return AttrValues.asBoolean(get(session, SessionKeys.REMEMBER_ME), SessionKeys.REMEMBER_ME);
    }

    /**
     * 写入记住我标记（{@link Boolean}）。
     *
     * @param session    TokenSession
     * @param rememberMe 是否记住我
     */
    public static void setRememberMe(@NonNull SaSession session, boolean rememberMe) {
        session.set(SessionKeys.REMEMBER_ME, rememberMe);
    }

    /**
     * 写入 refresh_token（{@link String}）。
     *
     * @param session      TokenSession
     * @param refreshToken refresh_token 值
     */
    public static void setRefreshToken(@NonNull SaSession session, @NonNull String refreshToken) {
        session.set(SessionKeys.REFRESH_TOKEN, refreshToken);
    }

    @Nullable
    private static Object get(@Nullable SaSession session, @NonNull String key) {
        if (ObjectUtil.isNull(session)) {
            return null;
        }
        return session.get(key);
    }
}
