package com.lvpb.scorpio.framework.auth.event;

import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;

/**
 * 登录成功（会话已打开）。
 *
 * <p>打开会话瞬间 {@code UserContext} 往往尚未写入，会话主体以
 * {@link #sessionUserId} / {@link #username} 为准。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("auth.session.login")
@DomainEventVersion(1)
public class AuthLoginSuccessEvent extends DomainEvent {

    /** 会话主体用户 ID */
    private Long sessionUserId;
    /** 会话主体租户 ID */
    private Long sessionTenantId;
    /** 登录方式标识 */
    private String grantType;
    /** OAuth/业务 clientId */
    private String clientId;
    /** 端类型（ClientType.name） */
    private String clientType;
    /** 来源 IP */
    private String ip;
    /** 请求 UA */
    private String userAgent;
    /** 会话令牌（可空） */
    private String tokenValue;
    /** 登录名（可空） */
    private String username;

    /** 无参（Jackson / mq 预检）。 */
    public AuthLoginSuccessEvent() {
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
     * @param tokenValue 令牌值
     * @param username 用户名
     */
    public AuthLoginSuccessEvent(
            @Nullable Long sessionUserId,
            @Nullable Long sessionTenantId,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType,
            @Nullable String ip,
            @Nullable String userAgent,
            @Nullable String tokenValue,
            @Nullable String username) {
        this.sessionUserId = sessionUserId;
        this.sessionTenantId = sessionTenantId;
        this.grantType = grantType;
        this.clientId = clientId;
        this.clientType = clientType;
        this.ip = ip;
        this.userAgent = userAgent;
        this.tokenValue = tokenValue;
        this.username = username;
        setSource(AuthConstant.AUTH_EVENT_SOURCE);
        setAggregateId(sessionUserId);
        setAggregateType(AuthConstant.AUTH_AGGREGATE_TYPE);
    }
}
