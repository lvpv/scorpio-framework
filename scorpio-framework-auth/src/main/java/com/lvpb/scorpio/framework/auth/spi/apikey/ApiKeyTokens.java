package com.lvpb.scorpio.framework.auth.spi.apikey;

import cn.dev33.satoken.apikey.SaApiKeyManager;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * ApiKey 值形态判断（前缀读官方 {@code SaApiKeyConfig#getPrefix}，默认 {@code AK-}）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class ApiKeyTokens {

    private ApiKeyTokens() {
    }

    /**
     * 当前配置的 ApiKey 前缀（与 {@code sa-token.api-key.prefix} 一致）。
     *
     * @return 文本
     */
    @Nullable
    public static String configuredPrefix() {
        return SaApiKeyManager.getConfig().getPrefix();
    }

    /**
     * 请求 token 是否像 ApiKey（按官方前缀启发式分流）。
     *
     * <p>前缀为空时无法与会话 token 区分，返回 {@code false}（勿对所有请求做 ApiKey 校验）。</p>
     *
     * @param token 令牌
     * @return 是否成立
     */
    public static boolean looksLikeApiKey(@Nullable String token) {
        if ((!StringUtils.hasText(token))) {
            return false;
        }
        String prefix = configuredPrefix();
        if ((!StringUtils.hasText(prefix))) {
            return false;
        }
        return token.startsWith(prefix);
    }
}
