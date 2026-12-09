package com.lvpb.scorpio.framework.auth.session;

/**
 * TokenSession / Account-Session 键（对齐 forge：租户在 Session，不在 loginId）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class SessionKeys {

    /** TokenSession：用户 ID */
    public static final String USER_ID = "userId";
    /** TokenSession：当前租户 ID */
    public static final String TENANT_ID = "tenantId";
    /** TokenSession：登录名 */
    public static final String USERNAME = "username";
    /** TokenSession：客户端 ID（有值时与 Sa-Token deviceType 对齐） */
    public static final String CLIENT_ID = "clientId";

    /**
     * TokenSession：OAuth refresh_token。
     * 同一次登录多次刷新共用；在线用户按此聚合，登出/踢人按 refresh_token 清理。
     */
    public static final String REFRESH_TOKEN = "refreshToken";

    /** TokenSession：记住我标记（仅前端存储提示；不延长服务端 TTL） */
    public static final String REMEMBER_ME = "rememberMe";

    private SessionKeys() {
    }
}
