package com.lvpb.scorpio.framework.auth.event;

import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;

/**
 * 用户被踢下线（管理员踢人等，官方 kickout；顶人见 {@link AuthUserReplacedEvent}）。
 *
 * <p>{@link DomainEvent#getUserId()} 是发布时上下文操作者；会话主体用
 * {@link #sessionUserId}（踢人时两者常不同）。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("auth.session.kickout")
@DomainEventVersion(1)
public class AuthUserKickoutEvent extends DomainEvent {

    /** 会话主体用户 ID */
    private Long sessionUserId;
    /** 会话主体租户 ID（复合 loginId 租户段） */
    private Long sessionTenantId;
    /** 会话主体用户名（TokenSession 预载） */
    private String username;
    /** 登录方式标识（可空） */
    private String grantType;
    /** OAuth/业务 clientId */
    private String clientId;
    /** 端类型 */
    private String clientType;
    /** 来源 IP */
    private String ip;
    /** 请求 UA */
    private String userAgent;
    /** 会话令牌（可空） */
    private String tokenValue;

    /** 无参（Jackson / mq 预检）。 */
    public AuthUserKickoutEvent() {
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
    public AuthUserKickoutEvent(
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
