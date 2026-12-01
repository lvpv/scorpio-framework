package com.lvpb.scorpio.framework.auth.event;

import org.springframework.context.ApplicationEvent;

/**
 * 登录失败（username/grantType/ip/userAgent——防爆破分析数据源）。
 *
 * @author lvpb
 */
public class AuthLoginFailureEvent extends ApplicationEvent {

    /** 用户 ID */
    private final Long userId;
    /** 租户 ID（复合 loginId 的租户段） */
    private final Long tenantId;
    /** 登录方式（password/sms_code/social...） */
    private final String grantType;
    /** 来源 IP */
    private final String ip;
    /** 请求 UA */
    private final String userAgent;

    /**
     * 构造（六参全量——Kickout/Logout 场景 grantType/ip/ua 可传 null）。
     *
     * @param source    事件源
     * @param userId    用户 ID
     * @param tenantId  租户 ID
     * @param grantType 登录方式
     * @param ip        来源 IP
     * @param userAgent 请求 UA
     */
    public AuthLoginFailureEvent(Object source, Long userId, Long tenantId, String grantType, String ip, String userAgent) {
        super(source);
        this.userId = userId;
        this.tenantId = tenantId;
        this.grantType = grantType;
        this.ip = ip;
        this.userAgent = userAgent;
    }

    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getGrantType() { return grantType; }
    public String getIp() { return ip; }
    public String getUserAgent() { return userAgent; }
}
