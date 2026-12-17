package com.lvpb.scorpio.framework.auth.event;

import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;

/**
 * 登录失败（业务验密失败后经 {@code AuthSession#publishLoginFailure} 发出）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("auth.session.login_failure")
@DomainEventVersion(1)
public class AuthLoginFailureEvent extends DomainEvent {

    private Long sessionUserId;
    private Long sessionTenantId;
    private String grantType;
    private String clientId;
    private String clientType;
    private String ip;
    private String userAgent;
    private String username;
    private String failureCode;
    private String failureReason;

    /**
     * 创建实例。
     */
    public AuthLoginFailureEvent() {
    }

    /**
     * 创建实例。
     *
     * @param sessionUserId 会话用户标识
     * @param sessionTenantId 会话租户标识
     * @param grantType 授权类型
     * @param clientId 客户端标识
     * @param clientType 客户端类型
     * @param ip IP
     * @param userAgent 用户代理
     * @param username 用户名
     * @param failureCode 失败编码
     * @param failureReason 失败原因
     */
    public AuthLoginFailureEvent(
            @Nullable Long sessionUserId,
            @Nullable Long sessionTenantId,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType,
            @Nullable String ip,
            @Nullable String userAgent,
            @Nullable String username,
            @Nullable String failureCode,
            @Nullable String failureReason) {
        this.sessionUserId = sessionUserId;
        this.sessionTenantId = sessionTenantId;
        this.grantType = grantType;
        this.clientId = clientId;
        this.clientType = clientType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.username = username;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        setSource(AuthConstant.AUTH_EVENT_SOURCE);
        setAggregateId(sessionUserId);
        setAggregateType(AuthConstant.AUTH_AGGREGATE_TYPE);
    }
}
