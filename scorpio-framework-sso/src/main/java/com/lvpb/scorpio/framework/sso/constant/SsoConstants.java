package com.lvpb.scorpio.framework.sso.constant;

/**
 * SSO 模块常量（审计 grant、日志前缀等）。
 *
 * @author lvpb
 * @since 2026-12-11
 */
public final class SsoConstants {

    /** 审计透传：SSO 票据换本端会话 */
    public static final String GRANT_TYPE_SSO_TICKET = "sso_ticket";

    /** 日志前缀 */
    public static final String LOG_PREFIX = "[scorpio][sso]";

    private SsoConstants() {
    }
}
