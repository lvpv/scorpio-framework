package com.lvpb.scorpio.framework.auth.listener;

import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.auth.session.LoginExtraKeys;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.SessionKeys;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Sa-Token 生命周期 → {@link EventBus#publish} + {@link AuthProvider} 审计钩子。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
@RequiredArgsConstructor
public class AuthTokenListener implements SaTokenListener {

    private final ObjectProvider<EventBus> eventBusProvider;
    private final AuthProvider authProvider;

    @Override
    public void doLogin(String loginType, Object loginId, String tokenValue, SaLoginParameter loginModel) {
        Long userId = LoginIds.parseUserId(loginId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        Long tenantId = parseExtraLong(loginModel, LoginExtraKeys.TENANT_ID);
        String ip = String.valueOf(ObjectUtil.defaultIfNull(loginModel.getExtra(LoginExtraKeys.IP), ""));
        String ua = String.valueOf(ObjectUtil.defaultIfNull(
                loginModel.getExtra(LoginExtraKeys.USER_AGENT), ""));
        String grantType = String.valueOf(ObjectUtil.defaultIfNull(
                loginModel.getExtra(LoginExtraKeys.GRANT_TYPE), ""));
        String username = String.valueOf(ObjectUtil.defaultIfNull(
                loginModel.getExtra(LoginExtraKeys.USERNAME), ""));
        safeFire(() -> publish(new AuthLoginSuccessEvent(
                userId, tenantId, grantType, ip, ua, tokenValue, StrUtil.emptyToNull(username))));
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
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        safeFire(() -> publish(new AuthUserLogoutEvent(
                userId, readTokenSessionTenantId(), null, null, null, tokenValue)));
    }

    private void publishKickout(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        safeFire(() -> publish(new AuthUserKickoutEvent(
                userId, readTokenSessionTenantId(), null, null, null, tokenValue)));
    }

    private void publishReplaced(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        safeFire(() -> publish(new AuthUserReplacedEvent(
                userId, readTokenSessionTenantId(), null, null, null, tokenValue)));
    }

    private void publish(DomainEvent event) {
        EventBus bus = eventBusProvider.getIfAvailable();
        if (ObjectUtil.isNull(bus)) {
            log.debug("[scorpio][auth] 无 EventBus，跳过领域事件 {}", event.getClass().getSimpleName());
            return;
        }
        bus.publish(event);
    }

    @Nullable
    private Long readTokenSessionTenantId() {
        try {
            Object value = cn.dev33.satoken.stp.StpUtil.getTokenSession().get(SessionKeys.TENANT_ID);
            if (ObjectUtil.isNull(value)) {
                return null;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            return Long.valueOf(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private static Long parseExtraLong(SaLoginParameter loginModel, String key) {
        Object raw = loginModel.getExtra(key);
        if (ObjectUtil.isNull(raw)) {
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

    private void safeFire(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("[scorpio] 认证事件转发异常（已吞并，防中断登录链路）：{}", ex.getMessage(), ex);
        }
    }
}
