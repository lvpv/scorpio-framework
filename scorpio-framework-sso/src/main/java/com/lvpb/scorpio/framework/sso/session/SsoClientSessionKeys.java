package com.lvpb.scorpio.framework.sso.session;

/**
 * SSO Client 票据登录后写入 TokenSession 的键（与 {@code AuthSession} 预载并列）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
public final class SsoClientSessionKeys {

    /** 认证中心侧 token（换票结果 ctr.tokenValue——被纳管端拉 userinfo / 权限用） */
    public static final String CENTER_TOKEN = "centerToken";

    /** 中心设备实例 ID（换票结果 ctr.deviceId——供单设备注销对齐） */
    public static final String DEVICE_ID = "deviceId";

    private SsoClientSessionKeys() {
    }
}
