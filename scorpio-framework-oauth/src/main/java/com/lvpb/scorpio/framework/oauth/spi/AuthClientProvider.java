package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.Nullable;

/**
 * OAuth2 客户端数据源 SPI（业务 DB / 配置中心实现；未实现时回退
 * {@code sa-token.oauth2-server.clients.*}）。
 *
 * @author lvpb
 * @since 2026-12-05
 */
public interface AuthClientProvider {

    /**
     * 按 clientId 查客户端；未注册返回 null。
     */
    @Nullable
    ClientConfig findByClientId(String clientId);

    /**
     * 自定义 OpenId；返回 null 走 Sa-Token 默认 hash。
     */
    @Nullable
    default String getOpenid(String clientId, Long userId) {
        return null;
    }

    /**
     * 自定义 UnionId；返回 null 走 Sa-Token 默认 hash。
     */
    @Nullable
    default String getUnionid(String subjectId, Long userId) {
        return null;
    }
}
