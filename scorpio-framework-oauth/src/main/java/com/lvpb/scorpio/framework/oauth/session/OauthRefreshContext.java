package com.lvpb.scorpio.framework.oauth.session;

import cn.dev33.satoken.oauth2.data.model.RefreshTokenModel;
import org.jspecify.annotations.Nullable;

/**
 * refresh_token 换票线程上下文：供 Strategy 在签发 AT 时强制新建 Sa 会话。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class OauthRefreshContext {

    private static final ThreadLocal<RefreshTokenModel> CURRENT = new ThreadLocal<>();

    private OauthRefreshContext() {
    }

    /** 进入 refresh 换票；{@code refreshToken} 可空（异常路径仍应 {@link #clear()}）。 */
    public static void begin(@Nullable RefreshTokenModel refreshToken) {
        CURRENT.set(refreshToken);
    }

    /** 清理线程上下文，避免泄漏到后续请求。 */
    public static void clear() {
        CURRENT.remove();
    }

    /** 当前换票使用的 refresh_token 模型；非 refresh 路径为 null。 */
    @Nullable
    public static RefreshTokenModel current() {
        return CURRENT.get();
    }
}
