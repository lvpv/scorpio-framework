package com.lvpb.scorpio.framework.sso.constant;

/**
 * 业务自定义 SSO 推送消息类型（官方 {@code signout}/{@code logoutCall}/{@code checkTicket}
 * 禁止占用）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class SsoMessageTypes {

    /**
     * 权限缓存刷新：中心改角色/权限后推给 Client，本端按 {@code loginId} 重载权限。
     *
     * <p>载荷约定：{@code loginId}（必填，与中心 loginId 一致，通常为 userId）。</p>
     */
    public static final String PERM_REFRESH = "permRefresh";

    private SsoMessageTypes() {
    }
}
