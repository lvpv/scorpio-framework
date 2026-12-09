package com.lvpb.scorpio.framework.auth.constant;

public final class AuthConstant {

    private AuthConstant() {}

    public static final String AUTHORIZATION_HEADER = "Authorization";

    public static final String AUTHORIZATION_PREFIX = "Bearer";

    public static final String ACTOR_TYPE_KEY = "actorType";

    public static final String AUTH_EVENT_SOURCE = "scorpio-auth";

    public static final String AUTH_AGGREGATE_TYPE = "AuthSession";

    public static final String FORWARDED_HEADER_KEY = "X-Forwarded-For";

    public static final String CONTENT_TYPE_KEY = "Content-Type";

    /** 第一方登录请求 / 响应常用字段 */
    public static final String USERNAME = "username";

    public static final String PASSWORD = "password";

    public static final String TOKEN_VALUE = "tokenValue";
}
