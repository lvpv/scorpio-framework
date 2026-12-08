package com.lvpb.scorpio.framework.auth.session;

/**
 * {@code SaLoginParameter#setExtra} / {@code getExtra} 键（登录透传，供 Listener 审计读取）。
 *
 * <p>与 {@link SessionKeys} 中同名语义键保持相同字符串，避免登录 Extra 与 TokenSession 漂移。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class LoginExtraKeys {

    /** 来源 IP */
    public static final String IP = "ip";

    /** User-Agent */
    public static final String USER_AGENT = "userAgent";

    /** 登录方式标识（业务透传，auth 不解释） */
    public static final String GRANT_TYPE = "grantType";

    /** 登录名（与 {@link SessionKeys#USERNAME} 同值） */
    public static final String USERNAME = SessionKeys.USERNAME;

    /** 租户 ID（与 {@link SessionKeys#TENANT_ID} 同值） */
    public static final String TENANT_ID = SessionKeys.TENANT_ID;

    /** 客户端 ID（与 {@link SessionKeys#CLIENT_ID} 同值） */
    public static final String CLIENT_ID = SessionKeys.CLIENT_ID;

    /** 端类型名（ClientType.name，审计用；互斥桶以 clientId/deviceType 为准） */
    public static final String DEVICE = "device";

    private LoginExtraKeys() {
    }
}
