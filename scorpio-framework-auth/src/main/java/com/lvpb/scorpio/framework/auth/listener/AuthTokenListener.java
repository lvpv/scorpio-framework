package com.lvpb.scorpio.framework.auth.listener;

import java.util.Objects;

import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import com.lvpb.scorpio.framework.auth.event.AuthDomainEventPublisher;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.auth.session.LoginExtraKeys;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.SessionKeys;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Sa-Token 生命周期 → 领域事件（EventBus 或本地 Spring 事件）+ {@link AuthProvider} 审计钩子。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
@RequiredArgsConstructor
public class AuthTokenListener implements SaTokenListener {

    private final ObjectProvider<EventBus> eventBusProvider;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final AuthProvider authProvider;

    @Override
    public void doLogin(String loginType, Object loginId, String tokenValue, SaLoginParameter loginModel) {
        Long userId = LoginIds.parseUserId(loginId);
        if (userId == null) {
            return;
        }
        Long tenantId = parseExtraLong(loginModel, LoginExtraKeys.TENANT_ID);
        String ip = extraText(loginModel, LoginExtraKeys.IP);
        String ua = extraText(loginModel, LoginExtraKeys.USER_AGENT);
        String grantType = extraText(loginModel, LoginExtraKeys.GRANT_TYPE);
        String username = extraText(loginModel, LoginExtraKeys.USERNAME);
        String clientId = extraText(loginModel, LoginExtraKeys.CLIENT_ID);
        String clientType = extraText(loginModel, LoginExtraKeys.DEVICE);
        // OAuth refresh 换票也会 StpUtil.login 发新 Sa≡AT，不当作一次登录审计
        if (java.util.Objects.equals(("refresh_token"), (grantType))) {
            return;
        }
        safeFire(() -> publish(new AuthLoginSuccessEvent(
                userId, tenantId, grantType, clientId, clientType, ip, ua, tokenValue, username)));
        safeFire(() -> authProvider.onLoginSuccess(userId, grantType, ip, ua));
    }

    @Override
    public void doBeforeLogout(String loginType, Object loginId, String tokenValue,
                               SaLogoutParameter logoutParameter) {
        publishLogout(loginId, tokenValue);
    }

    @Override
    public void doBeforeKickout(String loginType, Object loginId, String tokenValue,
                                SaLogoutParameter logoutParameter) {
        publishKickout(loginId, tokenValue);
    }

    @Override
    public void doBeforeReplaced(String loginType, Object loginId, String tokenValue,
                                 SaLogoutParameter logoutParameter) {
        publishReplaced(loginId, tokenValue);
    }

    @Override
    public void doLogout(String loginType, Object loginId, String tokenValue) {
    }

    @Override
    public void doKickout(String loginType, Object loginId, String tokenValue) {
    }

    @Override
    public void doReplaced(String loginType, Object loginId, String tokenValue) {
    }

    public void doLogoutByLoginId(String loginType, Object loginId, String device) {
        publishLogout(loginId, null);
    }

    @Override
    public void doRenewTimeout(String loginType, Object loginId, String tokenValue, long timeout) {
    }

    @Override
    public void doLogoutSession(String id) {
    }

    @Override
    public void doDisable(String loginType, Object loginId, String service, int level, long disableTime) {
    }

    @Override
    public void doUntieDisable(String loginType, Object loginId, String service) {
    }

    @Override
    public void doOpenSafe(String loginType, String tokenValue, String service, long safeTime) {
    }

    @Override
    public void doCloseSafe(String loginType, String tokenValue, String service) {
    }

    @Override
    public void doCreateSession(String id) {
    }

    private void publishLogout(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (userId == null) {
            return;
        }
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = ((RequestContext.getClientIp()) == null || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = ((RequestContext.getUserAgent()) == null || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
        safeFire(() -> publish(new AuthUserLogoutEvent(
                userId,
                snap.tenantId(),
                snap.username(),
                snap.grantType(),
                snap.clientId(),
                snap.clientType(),
                ip,
                ua,
                tokenValue)));
    }

    private void publishKickout(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (userId == null) {
            return;
        }
        // 必须在清会话前读被踢 token 的 TokenSession（并发登录踢旧票时当前上下文无用户名）
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = ((RequestContext.getClientIp()) == null || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = ((RequestContext.getUserAgent()) == null || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
        safeFire(() -> publish(new AuthUserKickoutEvent(
                userId,
                snap.tenantId(),
                snap.username(),
                snap.grantType(),
                snap.clientId(),
                snap.clientType(),
                ip,
                ua,
                tokenValue)));
    }

    private void publishReplaced(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (userId == null) {
            return;
        }
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = ((RequestContext.getClientIp()) == null || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = ((RequestContext.getUserAgent()) == null || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
        safeFire(() -> publish(new AuthUserReplacedEvent(
                userId,
                snap.tenantId(),
                snap.username(),
                snap.grantType(),
                snap.clientId(),
                snap.clientType(),
                ip,
                ua,
                tokenValue)));
    }

    private void publish(DomainEvent event) {
        AuthDomainEventPublisher.publish(eventBusProvider, applicationEventPublisher, event);
    }

    /**
     * 读被操作 token 的会话快照；无 username 时回源 {@link AuthProvider#findByUserId}。
     */
    private SessionSnapshot readSessionSnapshot(@Nullable String tokenValue, @NonNull Long userId) {
        Long tenantId = null;
        String username = null;
        String grantType = null;
        String clientId = null;
        String clientType = null;
        try {
            cn.dev33.satoken.session.SaSession session = null;
            if ((tokenValue != null && !tokenValue.isBlank())) {
                session = cn.dev33.satoken.stp.StpUtil.getTokenSessionByToken(tokenValue);
            }
            if (session == null) {
                session = cn.dev33.satoken.stp.StpUtil.getTokenSession();
            }
            if (session != null) {
                tenantId = toLong(session.get(SessionKeys.TENANT_ID));
                username = emptyToNull(String.valueOf(
                        Objects.requireNonNullElse(session.get(SessionKeys.USERNAME), "")));
                grantType = emptyToNull(String.valueOf(
                        Objects.requireNonNullElse(session.get(LoginExtraKeys.GRANT_TYPE), "")));
                clientId = emptyToNull(String.valueOf(
                        Objects.requireNonNullElse(session.get(SessionKeys.CLIENT_ID), "")));
                clientType = emptyToNull(String.valueOf(
                        Objects.requireNonNullElse(session.get(LoginExtraKeys.DEVICE), "")));
            }
        } catch (Exception ignored) {
            // 会话已失效时降级 AuthProvider
        }
        if ((username == null || username.isBlank())) {
            try {
                var user = authProvider.findByUserId(userId);
                if (user != null) {
                    username = ((user.username()) == null || (user.username()).isEmpty() ? null : (user.username()));
                }
            } catch (Exception ignored) {
                // ignore
            }
        }
        return new SessionSnapshot(tenantId, username, grantType, clientId, clientType);
    }

    @Nullable
    private static Long toLong(@Nullable Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record SessionSnapshot(
            @Nullable Long tenantId,
            @Nullable String username,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType) {
    }

    @Nullable
    private static Long parseExtraLong(SaLoginParameter loginModel, String key) {
        Object raw = loginModel.getExtra(key);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Nullable
    private static String extraText(SaLoginParameter loginModel, String key) {
        Object raw = loginModel.getExtra(key);
        if (raw == null) {
            return null;
        }
        return ((String.valueOf(raw).trim()) == null || (String.valueOf(raw).trim()).isEmpty() ? null : (String.valueOf(raw).trim()));
    }

    private void safeFire(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("[scorpio] 认证事件转发异常（已吞并，防中断登录链路）：{}", ex.getMessage(), ex);
        }
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() || "null".equals(value) ? null : value;
    }
}
