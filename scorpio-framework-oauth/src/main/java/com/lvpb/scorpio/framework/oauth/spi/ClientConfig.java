package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 业务侧客户端配置（桥转译为 SaClientModel，不外泄组件模型）。
 *
 * @author lvpb
 * @since 2026-12-05
 */
public record ClientConfig(
        String clientId,
        String clientSecret,
        boolean trusted,
        @Nullable String subjectId,
        List<String> allowGrantTypes,
        @Nullable List<String> allowPlatforms,
        List<String> contractScopes,
        List<String> allowRedirectUris,
        long accessTokenTimeout,
        long refreshTokenTimeout,
        long clientTokenTimeout,
        @Nullable Boolean isNewRefresh,
        @Nullable Boolean concurrent,
        @Nullable Boolean share,
        @Nullable Integer maxLoginCount) {

    public ClientConfig(
            String clientId,
            String clientSecret,
            boolean trusted,
            @Nullable String subjectId,
            List<String> allowGrantTypes,
            @Nullable List<String> allowPlatforms,
            List<String> contractScopes,
            List<String> allowRedirectUris,
            long accessTokenTimeout,
            long refreshTokenTimeout,
            long clientTokenTimeout,
            @Nullable Boolean isNewRefresh) {
        this(clientId, clientSecret, trusted, subjectId, allowGrantTypes, allowPlatforms,
                contractScopes, allowRedirectUris, accessTokenTimeout, refreshTokenTimeout,
                clientTokenTimeout, isNewRefresh, null, null, null);
    }
}
