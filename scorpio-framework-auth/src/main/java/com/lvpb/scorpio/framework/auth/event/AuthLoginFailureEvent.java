package com.lvpb.scorpio.framework.auth.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 登录失败（username/grantType/ip/userAgent/failureCode/failureReason——防爆破与审计数据源）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Getter
public class AuthLoginFailureEvent extends ApplicationEvent {

    /** 用户 ID（未知用户时可为 null） */
    private final Long userId;
    /** 租户 ID */
    private final Long tenantId;
    /** 登录方式 */
    private final String grantType;
    /** 来源 IP */
    private final String ip;
    /** 请求 UA */
    private final String userAgent;
    /** 尝试登录名 */
    private final String username;
    /** 失败码（业务/框架码） */
    private final String failureCode;
    /** 失败原因（人读） */
    private final String failureReason;

    /**
     * 兼容六参构造（无失败明细）。
     */
    public AuthLoginFailureEvent(Object source, Long userId, Long tenantId, String grantType, String ip,
                                 String userAgent) {
        this(source, userId, tenantId, grantType, ip, userAgent, null, null, null);
    }

    /**
     * 全量构造。
     *
     * @param source        事件源
     * @param userId        用户 ID（可空）
     * @param tenantId      租户 ID（可空）
     * @param grantType     登录方式
     * @param ip            来源 IP
     * @param userAgent     请求 UA
     * @param username      尝试登录名
     * @param failureCode   失败码
     * @param failureReason 失败原因
     */
    public AuthLoginFailureEvent(Object source, Long userId, Long tenantId, String grantType, String ip,
                                 String userAgent, String username, String failureCode, String failureReason) {
        super(source);
        this.userId = userId;
        this.tenantId = tenantId;
        this.grantType = grantType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.username = username;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
    }
}
