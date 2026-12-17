package com.lvpb.scorpio.framework.oauth.client;

import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.Objects;

/**
 * 从客户端登记簿读超时 / 会话并发策略（第一方 AT/会话与开放协议共用）。
 *
 * <p>Sa≡AT 寿命始终取 {@link #accessSeconds}；{@link #refreshSeconds} 只用于 RT 与前端「记住我」可静默续期上限。
 * 并发字段仅当 Loader 返回 {@link ScorpioClientModel} 且对应属性非 null 时覆盖全局。</p>
 *
 * @author lvpb
 * @since 2026-12-08
 */
public final class OauthClientPolicy {

    private static final long DEFAULT_ACCESS_SECONDS = 7200L;
    private static final long DEFAULT_REFRESH_SECONDS = 2592000L;

    private OauthClientPolicy() {
    }

    /**
     * 客户端级会话并发覆盖（可全 null）。
     *
     * @param concurrent    覆盖 is-concurrent；null=全局
     * @param share         覆盖 is-share；null=全局
     * @param maxLoginCount 覆盖 maxLoginCount；null=全局
     */
    public record SessionConcurrency(
            @Nullable Boolean concurrent,
            @Nullable Boolean share,
            @Nullable Integer maxLoginCount) {

        /**
         * 返回未覆盖任何全局项的空策略。
         *
         * @return 新的实例
         */
        public static SessionConcurrency empty() {
            return new SessionConcurrency(null, null, null);
        }
    }

    /**
     * 返回访问令牌有效秒数。
     *
     * @param clientId 客户端标识
     * @return 数值
     */
    public static long accessSeconds(@Nullable String clientId) {
        SaClientModel client = getClientModel(clientId);
        if (Objects.isNull(client) || client.getAccessTokenTimeout() <= 0L) {
            return DEFAULT_ACCESS_SECONDS;
        }
        return client.getAccessTokenTimeout();
    }

    /**
     * 返回刷新令牌有效秒数。
     *
     * @param clientId 客户端标识
     * @return 数值
     */
    public static long refreshSeconds(@Nullable String clientId) {
        SaClientModel client = getClientModel(clientId);
        if (Objects.isNull(client) || client.getRefreshTokenTimeout() <= 0L) {
            return DEFAULT_REFRESH_SECONDS;
        }
        return client.getRefreshTokenTimeout();
    }

    /**
     * 读客户端并发策略；未扩展模型或未配置时返回全 null（跟全局）。
     *
     * @param clientId 客户端标识
     * @return 新的实例
     */
    public static SessionConcurrency sessionConcurrency(@Nullable String clientId) {
        SaClientModel client = getClientModel(clientId);
        if (!(client instanceof ScorpioClientModel scorpio)) {
            return SessionConcurrency.empty();
        }
        return new SessionConcurrency(
                scorpio.getConcurrent(), scorpio.getShare(), scorpio.getMaxLoginCount());
    }

    @Nullable
    private static SaClientModel getClientModel(@Nullable String clientId) {
        if ((!StringUtils.hasText(clientId))) {
            return null;
        }
        return SaOAuth2Manager.getDataLoader().getClientModel(clientId);
    }
}
