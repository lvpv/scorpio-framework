package com.lvpb.scorpio.framework.oauth.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * oauth 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum OAuthReason implements FrameworkReason {

    /** AuthClientProvider 未实现且 sa-token.oauth2-server.clients 未配置 */
    CLIENT_PROVIDER_REQUIRED("AuthClientProvider 未实现且 sa-token.oauth2-server.clients 未配置——OAuth2 Server 零客户端，请实现 SPI 或配置官方 yml 注册表"),
    /** 本应用处于 SSO 纳管态，授权码模式不可用 */
    SSO_MANAGED_GRANT_BLOCKED("本应用处于 SSO 纳管态，授权码模式不可用——请经上游认证中心级联登录，或从 client 的 allowGrantTypes 排除授权码模式"),
    /** OAuth2 协议处理异常 */
    OAUTH_ERROR("OAuth2 协议处理异常");

    private final String message;

    OAuthReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "oauth";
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
