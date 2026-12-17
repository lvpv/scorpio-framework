package com.lvpb.scorpio.framework.auth.event;

import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;

/**
 * 用户被顶下线（同端互斥登录，官方 replaced，≠ kickout）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("auth.session.replaced")
@DomainEventVersion(1)
public class AuthUserReplacedEvent extends DomainEvent {

    private Long sessionUserId;
    private Long sessionTenantId;
    private String username;
    private String grantType;
    private String clientId;
    private String clientType;
    private String ip;
    private String userAgent;
    private String tokenValue;

    /**
     * 创建实例。
     */
    public AuthUserReplacedEvent() {
    }

    /**
     * 创建实例。
     *
     * @param sessionUserId 会话用户标识
     * @param sessionTenantId 会话租户标识
     * @param username 用户名
     * @param grantType 授权类型
     * @param clientId 客户端标识
     * @param clientType 客户端类型
     * @param ip IP
     * @param userAgent 用户代理
     * @param tokenValue 令牌值
     */
    public AuthUserReplacedEvent(
            @Nullable Long sessionUserId,
            @Nullable Long sessionTenantId,
            @Nullable String username,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType,
            @Nullable String ip,
            @Nullable String userAgent,
            @Nullable String tokenValue) {
        this.sessionUserId = sessionUserId;
        this.sessionTenantId = sessionTenantId;
        this.username = username;
        this.grantType = grantType;
        this.clientId = clientId;
        this.clientType = clientType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.tokenValue = tokenValue;
        setSource(AuthConstant.AUTH_EVENT_SOURCE);
        setAggregateId(sessionUserId);
        setAggregateType(AuthConstant.AUTH_AGGREGATE_TYPE);
    }
}
