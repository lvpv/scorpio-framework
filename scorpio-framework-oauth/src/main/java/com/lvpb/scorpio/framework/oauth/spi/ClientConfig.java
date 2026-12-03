package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * OAuth2 客户端配置（18 号规格 Q-O05——ClientConfig 统一模型）
 *
 * <p>17 号三处收敛的载体：Q-A06 客户端三元组 + Q-A12 trusted 护栏 +
 * grant 扩展的 allowGrantTypes。桥转译 SaClientModel 时全量映射。</p>
 *
 * @param clientId        客户端 ID
 * @param clientSecret    密钥
 * @param trusted         是否自有可信客户端（密码模式限定——17 号 Q-A12 护栏）
 * @param subjectId       开放平台主体 ID（UnionId 分组锚——同主体应用共享 unionId）
 * @param allowGrantTypes 允许的授权模式（内置+自定义如 sms_code/social）
 * @param allowPlatforms  social 模式允许的平台子集（可空——不限）
 * @param contractScopes  契约授权的 scope 清单
 * @param allowRedirectUris   回调白名单
 * @param accessTokenTimeout  access-token 有效期（秒）
 * @param refreshTokenTimeout refresh-token 有效期秒（v1.1 补——-1 不设置走组件默认）
 * @param clientTokenTimeout  client_credentials 模式 token 有效期秒（-1 走组件默认）
 * @param isNewRefresh        刷新时是否生成新 refresh-token（null 走组件默认）
 * @param concurrent          同端是否允许并发登录（null 走全局 satoken）；false=互斥
 * @param share               多人登录是否共用 token（null 走全局）
 * @param maxLoginCount       同账号最大登录数；-1 不限（null 走全局）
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

    /**
     * 兼容旧 12 参构造（无会话互斥字段——全部 null 走全局）。
     */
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
