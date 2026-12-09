package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 单个社交平台接入配置（业务库表或 yml 均可）。
 *
 * @param platform      平台枚举
 * @param clientId      应用 ID / AppKey
 * @param clientSecret  应用密钥
 * @param redirectUri   授权回调地址
 * @param authorizeUrl  授权页 URL 覆盖（可空→连接器默认）
 * @param tokenUrl      换 token URL 覆盖（可空）
 * @param userInfoUrl   用户信息 URL 覆盖（可空）
 * @param httpTimeoutMs HTTP 超时毫秒（≤0 时回落 {@link SocialConstants#HTTP_TIMEOUT_MS}）
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialPlatformConfig(
        @NonNull SocialPlatform platform,
        @NonNull String clientId,
        @NonNull String clientSecret,
        @NonNull String redirectUri,
        @Nullable String authorizeUrl,
        @Nullable String tokenUrl,
        @Nullable String userInfoUrl,
        int httpTimeoutMs) {

    /**
     * 规范化超时：≤0 使用默认常量。
     */
    public SocialPlatformConfig {
        if (httpTimeoutMs <= 0) {
            httpTimeoutMs = SocialConstants.HTTP_TIMEOUT_MS;
        }
    }
}
