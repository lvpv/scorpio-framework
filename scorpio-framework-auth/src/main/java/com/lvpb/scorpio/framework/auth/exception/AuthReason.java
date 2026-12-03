package com.lvpb.scorpio.framework.auth.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * auth 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum AuthReason implements FrameworkReason {

    /** AuthDataProvider 未注册——auth 模块要求业务实现租户/用户数据 SPI */
    AUTH_PROVIDER_REQUIRED("AuthDataProvider 未注册——auth 模块要求业务实现租户/用户数据 SPI"),

    /** AuthClientProvider 未注册——OAuth2 Server 需要 client 数据 SPI */
    CLIENT_PROVIDER_REQUIRED("AuthClientProvider 未注册——OAuth2 Server 需要 client 数据 SPI"),

    /** scorpio.oauth.enabled=true 需要 scorpio-framework-oauth 模块 */
    LOGIN_MODE_OAUTH_REQUIRED("scorpio.oauth.enabled=true 需要 scorpio-framework-oauth 模块"),

    /** 同一 grantType 注册了多个 LoginStrategy */
    DUPLICATE_GRANT_TYPE("同一 grantType 注册了多个 LoginStrategy，启动失败");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    AuthReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "auth";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
