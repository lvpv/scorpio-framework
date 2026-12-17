package com.lvpb.scorpio.framework.auth.session;

import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 登录建会话参数（auth 只认已认证身份，不验密码/短信等）。
 *
 * <p>谁验密、是否走 oauth，由业务模块决定；验过后再调 {@link AuthSession#login}。
 * {@code ip}/{@code userAgent} 可空——{@link AuthSession} 会回落
 * {@link RequestContext}；显式传入则覆盖。</p>
 *
 * <p>{@code clientId} 与 {@code device} 分工：客户端身份用 {@code clientId}（有值时作为
 * Sa-Token deviceType，同用户多客户端互不覆盖）；{@code device} 仍是端类型，用于超时矩阵兜底。</p>
 *
 * @param userId          用户 ID（必填）
 * @param tenantId        当前租户 ID（可空→平台租户兜底写入 TokenSession）
 * @param clientId        OAuth/业务客户端 ID（可空；有值则会话按客户端隔离）
 * @param device          设备/端类型（可空→ADMIN_WEB；有 clientId 时不作为 deviceType）
 * @param ip              来源 IP（可空→RequestContext.clientIp）
 * @param userAgent       UA（可空→RequestContext.userAgent）
 * @param username        登录名（预载 TokenSession，可空）
 * @param grantType       方式标识（仅审计透传，auth 不解释；可空）
 * @param concurrent      覆盖全局 is-concurrent（可空）
 * @param share           覆盖全局 is-share（可空）
 * @param maxLoginCount   覆盖全局 maxLoginCount（可空）
 * @param timeoutSeconds  本会话绝对寿命秒（可空→回落设备/全局配置；OAuth 第一方固定传客户端 access）
 * @param deviceId        Sa-Token 设备实例 ID（可空；SSO ticket 透传，供单设备注销）
 * @param payload         业务自组扩展载荷，原样进 {@link SessionToken}（可空）
 *
 * @author lvpb
 * @since 2026-12-04
 */
public record SessionLoginRequest(
        @NonNull Long userId,
        @Nullable Long tenantId,
        @Nullable String clientId,
        @Nullable ClientType device,
        @Nullable String ip,
        @Nullable String userAgent,
        @Nullable String username,
        @Nullable String grantType,
        @Nullable Boolean concurrent,
        @Nullable Boolean share,
        @Nullable Integer maxLoginCount,
        @Nullable Long timeoutSeconds,
        @Nullable String deviceId,
        @Nullable Object payload) {

    /** 最小：仅用户 ID（ip/UA 走 RequestContext）。 */
    public static SessionLoginRequest of(@NonNull Long userId) {
        return new SessionLoginRequest(
                userId, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    /** 用户 + 租户 + 登录名（ip/UA 走 RequestContext）。 */
    public static SessionLoginRequest of(
            @NonNull Long userId,
            @Nullable Long tenantId,
            @Nullable String username) {
        return new SessionLoginRequest(
                userId, tenantId, null, null, null, null, username, null, null, null, null, null, null, null);
    }

    /** 用户 + 租户 + 设备 + 登录名（ip/UA 走 RequestContext）。 */
    public static SessionLoginRequest of(
            @NonNull Long userId,
            @Nullable Long tenantId,
            @Nullable ClientType device,
            @Nullable String username) {
        return new SessionLoginRequest(
                userId, tenantId, null, device, null, null, username, null, null, null, null, null, null, null);
    }

    /** 用户 + 客户端 + 端类型 + 登录名（第一方 / 开放协议常用）。 */
    public static SessionLoginRequest of(
            @NonNull Long userId,
            @Nullable Long tenantId,
            @Nullable String clientId,
            @Nullable ClientType device,
            @Nullable String username) {
        return new SessionLoginRequest(
                userId, tenantId, clientId, device, null, null, username, null, null, null, null, null, null, null);
    }

    /** 全量审计字段（显式 ip/UA 覆盖 RequestContext）。 */
    public static SessionLoginRequest of(
            @NonNull Long userId,
            @Nullable Long tenantId,
            @Nullable ClientType device,
            @Nullable String ip,
            @Nullable String userAgent,
            @Nullable String username) {
        return new SessionLoginRequest(
                userId, tenantId, null, device, ip, userAgent, username, null, null, null, null, null, null, null);
    }
}
