package com.lvpb.scorpio.framework.sso.session;

/**
 * SSO Client 票据登录后写入 TokenSession 的键（与 AuthFacade 预载并列）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
public final class SsoClientSessionKeys {

    /** 认证中心侧 token（换票结果 ctr.tokenValue——被纳管端拉 userinfo / 权限用） */
    public static final String CENTER_TOKEN = "centerToken";

    private SsoClientSessionKeys() {
    }
}
