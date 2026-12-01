package com.lvpb.scorpio.framework.auth.event;

import org.springframework.context.ApplicationEvent;

/**
 * 用户被踢下线（userId/tenantId/device——互斥挤下线/管理员踢人）。
 *
 * @author lvpb
 */
public class AuthUserKickoutEvent extends ApplicationEvent {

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
    /** 会话令牌（doLogin/doLogout/doKickout 回调自带；按 loginId 注销等无会话上下文场景为 null） */
    private final String tokenValue;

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
    public AuthUserKickoutEvent(Object source, Long userId, Long tenantId, String grantType, String ip, String userAgent) {
        super(source);
        this.userId = userId;
        this.tenantId = tenantId;
        this.grantType = grantType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.tokenValue = null;
    }

    /**
     * 构造（七参——带会话令牌：订阅方落在线会话表用）。
     *
     * @param tokenValue 会话令牌（可空）
     */
    public AuthUserKickoutEvent(Object source, Long userId, Long tenantId, String grantType, String ip, String userAgent, String tokenValue) {
        super(source);
        this.userId = userId;
        this.tenantId = tenantId;
        this.grantType = grantType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.tokenValue = tokenValue;
    }

    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getGrantType() { return grantType; }
    public String getIp() { return ip; }
    public String getUserAgent() { return userAgent; }
    public String getTokenValue() { return tokenValue; }
}
