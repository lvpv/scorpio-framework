package com.lvpb.scorpio.framework.auth.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 登录成功（审计五元组载荷：userId/tenantId/username/grantType/ip/userAgent——业务订阅记录登录日志）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Getter
public class AuthLoginSuccessEvent extends ApplicationEvent {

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
    /** 登录名（F36：登录成功时刻 UserContext 尚未写入，订阅方（登录日志）此前恒取 null——载荷直带） */
    private final String username;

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
    public AuthLoginSuccessEvent(Object source, Long userId, Long tenantId, String grantType, String ip,
                                 String userAgent) {
        this(source, userId, tenantId, grantType, ip, userAgent, null, null);
    }

    /**
     * 构造（七参——带会话令牌：订阅方落在线会话表用）。
     *
     * @param source     事件源
     * @param userId     用户 ID
     * @param tenantId   租户 ID
     * @param grantType  登录方式
     * @param ip         来源 IP
     * @param userAgent  请求 UA
     * @param tokenValue 会话令牌（可空）
     */
    public AuthLoginSuccessEvent(Object source, Long userId, Long tenantId, String grantType, String ip,
                                 String userAgent, String tokenValue) {
        this(source, userId, tenantId, grantType, ip, userAgent, tokenValue, null);
    }

    /**
     * 构造（八参——带登录名：F36 订阅方记录登录日志 username 用）。
     *
     * @param source     事件源
     * @param userId     用户 ID
     * @param tenantId   租户 ID
     * @param grantType  登录方式
     * @param ip         来源 IP
     * @param userAgent  请求 UA
     * @param tokenValue 会话令牌（可空）
     * @param username   登录名（可空——非登录入口触发时无）
     */
    public AuthLoginSuccessEvent(Object source, Long userId, Long tenantId, String grantType, String ip,
                                 String userAgent, String tokenValue, String username) {
        super(source);
        this.userId = userId;
        this.tenantId = tenantId;
        this.grantType = grantType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.tokenValue = tokenValue;
        this.username = username;
    }
}
