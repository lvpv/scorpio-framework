package com.lvpb.scorpio.framework.auth.websocket;

import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;

/**
 * 登出 / 踢人 / 顶人后关闭该用户的 WebSocket 连接。事件踢线走 Push.kick（Redis 档广播）。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@Slf4j
@RequiredArgsConstructor
public class WebsocketKickOnAuthEvents {

    private final RealtimePushService pushService;

    /**
     * @param event 注销
     */
    @EventListener
    public void onLogout(AuthUserLogoutEvent event) {
        kick(event.getSessionTenantId(), event.getSessionUserId(), "logout");
    }

    /**
     * @param event 踢人
     */
    @EventListener
    public void onKickout(AuthUserKickoutEvent event) {
        kick(event.getSessionTenantId(), event.getSessionUserId(), "kickout");
    }

    /**
     * @param event 顶人
     */
    @EventListener
    public void onReplaced(AuthUserReplacedEvent event) {
        kick(event.getSessionTenantId(), event.getSessionUserId(), "replaced");
    }

    private void kick(Long tenantId, Long userId, String reason) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId)) {
            return;
        }
        try {
            pushService.kick(tenantId, userId, reason);
        } catch (RuntimeException ex) {
            log.warn("[scorpio][auth-ws] kick 失败 tenant={} user={} reason={}: {}",
                    tenantId, userId, reason, ex.getMessage());
        }
    }
}
