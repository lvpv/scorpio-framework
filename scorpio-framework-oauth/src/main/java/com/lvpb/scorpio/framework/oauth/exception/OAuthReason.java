package com.lvpb.scorpio.framework.oauth.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * oauth 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum OAuthReason implements FrameworkReason {

    /** 客户端未注册 */
    CLIENT_NOT_FOUND("客户端未注册"),
    /** 非可信客户端不允许密码模式 */
    CLIENT_NOT_TRUSTED("非可信客户端不允许密码模式"),
    /** 客户端未开通此授权模式 */
    GRANT_TYPE_NOT_ALLOWED("客户端未开通此授权模式"),
    /** 回调地址不在客户端白名单内 */
    REDIRECT_URI_NOT_ALLOWED("回调地址不在客户端白名单内"),
    /** 请求的 scope 未在客户端契约授权范围内 */
    SCOPE_NOT_GRANTED("请求的 scope 未在客户端契约授权范围内"),
    /** 社交账号未绑定本平台用户 */
    SOCIAL_NOT_BOUND("社交账号未绑定本平台用户"),
    /** 账号或密码错误 */
    LOGIN_FAILED("账号或密码错误"),
    /** 账号已封禁或锁定 */
    LOGIN_LOCKED("账号已封禁或锁定"),
    /** 验证码错误或已过期 */
    SMS_CODE_INVALID("验证码错误或已过期"),
    /** AuthClientProvider 未实现且 sa-token.oauth2-server.clients 未配置——OAuth2 Server 零客户端，请实现 SPI 或配置官方 yml 注册表 */
    CLIENT_PROVIDER_REQUIRED("AuthClientProvider 未实现且 sa-token.oauth2-server.clients 未配置——OAuth2 Server 零客户端，请实现 SPI 或配置官方 yml 注册表"),
    /** 社交平台不在该客户端的允许平台白名单内 */
    PLATFORM_NOT_ALLOWED("社交平台不在该客户端的允许平台白名单内"),
    /** 本应用处于 SSO 纳管态，授权码模式不可用（浏览器登录环节与上游认证中心冲突）——请经上游认证中心级联登录，或从 client 的 allowGrantTypes 排除授权码模式 */
    SSO_MANAGED_GRANT_BLOCKED("本应用处于 SSO 纳管态，授权码模式不可用（浏览器登录环节与上游认证中心冲突）——请经上游认证中心级联登录，或从 client 的 allowGrantTypes 排除授权码模式"),
    /** OAuth2 凭证无效或已过期 */
    OAUTH_TOKEN_INVALID("OAuth2 凭证无效或已过期"),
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
