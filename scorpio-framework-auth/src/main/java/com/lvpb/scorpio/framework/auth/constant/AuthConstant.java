package com.lvpb.scorpio.framework.auth.constant;

/**
 * 认证模块使用的头名、会话键和事件名。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthConstant {

    private AuthConstant() {}

    /** HTTP Authorization 头名。 */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    /** Authorization 头中的 Bearer 前缀。 */
    public static final String AUTHORIZATION_PREFIX = "Bearer";

    /** 会话里操作者类型的键。 */
    public static final String ACTOR_TYPE_KEY = "actorType";

    /** 认证领域事件的来源名。 */
    public static final String AUTH_EVENT_SOURCE = "scorpio-auth";

    /** 认证会话聚合类型。 */
    public static final String AUTH_AGGREGATE_TYPE = "AuthSession";

    /** 反向代理传递的客户端 IP 头。 */
    public static final String FORWARDED_HEADER_KEY = "X-Forwarded-For";

    /** 固定取值 {@code Content-Type}。 */
    public static final String CONTENT_TYPE_KEY = "Content-Type";

    /** 第一方登录请求 / 响应常用字段 */
    public static final String USERNAME = "username";

    /** 固定取值 {@code password}。 */
    public static final String PASSWORD = "password";

    /** 固定取值 {@code tokenValue}。 */
    public static final String TOKEN_VALUE = "tokenValue";
}
