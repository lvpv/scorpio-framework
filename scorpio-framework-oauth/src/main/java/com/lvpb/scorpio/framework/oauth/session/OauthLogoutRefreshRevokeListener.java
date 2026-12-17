package com.lvpb.scorpio.framework.oauth.session;

import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;

/**
 * 中心会话注销时同步吊销 OAuth refresh_token，避免子系统 SLO 只废 AT 后管理台凭 RT 静默续登。
 *
 * @author lvpb
 * @since 2026-12-11
 */
@Slf4j
@RequiredArgsConstructor
public class OauthLogoutRefreshRevokeListener {

    private static final ThreadLocal<Boolean> REENTRANT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final OauthSessionService oauthSessionService;

    /**
     * 注销时吊销仍有效的刷新令牌。
     *
     * @param event 事件
     */
    @EventListener
    public void onLogout(AuthUserLogoutEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getSessionUserId())) {
            return;
        }
        // revokeByRefreshToken 内部 logoutByTokenValue 会再次发注销事件，避免重入拖慢注销
        if (Boolean.TRUE.equals(REENTRANT.get())) {
            return;
        }
        REENTRANT.set(Boolean.TRUE);
        try {
            oauthSessionService.revokeByAccessToken(event.getTokenValue(), event.getSessionUserId());
        } catch (RuntimeException ex) {
            log.warn("[scorpio][oauth] 注销联动吊销 refresh_token 失败: userId={}, err={}",
                    event.getSessionUserId(), ex.getMessage());
        } finally {
            REENTRANT.remove();
        }
    }
}
