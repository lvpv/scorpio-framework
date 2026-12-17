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
import org.springframework.util.StringUtils;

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

    /**
     * 按账号完成登录并建立会话。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     * @param loginModel 登录模型
     */
    @Override
    public void doLogin(String loginType, Object loginId, String tokenValue, SaLoginParameter loginModel) {
        Long userId = LoginIds.parseUserId(loginId);
        if (Objects.isNull(userId)) {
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

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     * @param logoutParameter 注销参数
     */
    @Override
    public void doBeforeLogout(String loginType, Object loginId, String tokenValue,
                               SaLogoutParameter logoutParameter) {
        publishLogout(loginId, tokenValue);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     * @param logoutParameter 注销参数
     */
    @Override
    public void doBeforeKickout(String loginType, Object loginId, String tokenValue,
                                SaLogoutParameter logoutParameter) {
        publishKickout(loginId, tokenValue);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     * @param logoutParameter 注销参数
     */
    @Override
    public void doBeforeReplaced(String loginType, Object loginId, String tokenValue,
                                 SaLogoutParameter logoutParameter) {
        publishReplaced(loginId, tokenValue);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     */
    @Override
    public void doLogout(String loginType, Object loginId, String tokenValue) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     */
    @Override
    public void doKickout(String loginType, Object loginId, String tokenValue) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     */
    @Override
    public void doReplaced(String loginType, Object loginId, String tokenValue) {
    }

    /**
     * 按登录标识注销。
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param device 设备
     */
    public void doLogoutByLoginId(String loginType, Object loginId, String device) {
        publishLogout(loginId, null);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param tokenValue 令牌值
     * @param timeout 超时
     */
    @Override
    public void doRenewTimeout(String loginType, Object loginId, String tokenValue, long timeout) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param id 标识
     */
    @Override
    public void doLogoutSession(String id) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param service 服务
     * @param level 级别
     * @param disableTime 禁用时间
     */
    @Override
    public void doDisable(String loginType, Object loginId, String service, int level, long disableTime) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param loginId 登录标识
     * @param service 服务
     */
    @Override
    public void doUntieDisable(String loginType, Object loginId, String service) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param tokenValue 令牌值
     * @param service 服务
     * @param safeTime 安全时间
     */
    @Override
    public void doOpenSafe(String loginType, String tokenValue, String service, long safeTime) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginType 登录类型
     * @param tokenValue 令牌值
     * @param service 服务
     */
    @Override
    public void doCloseSafe(String loginType, String tokenValue, String service) {
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param id 标识
     */
    @Override
    public void doCreateSession(String id) {
    }

    private void publishLogout(Object loginId, String tokenValue) {
        Long userId = LoginIds.parseUserId(loginId);
        if (Objects.isNull(userId)) {
            return;
        }
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = (Objects.isNull((RequestContext.getClientIp())) || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = (Objects.isNull((RequestContext.getUserAgent())) || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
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
        if (Objects.isNull(userId)) {
            return;
        }
        // 必须在清会话前读被踢 token 的 TokenSession（并发登录踢旧票时当前上下文无用户名）
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = (Objects.isNull((RequestContext.getClientIp())) || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = (Objects.isNull((RequestContext.getUserAgent())) || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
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
        if (Objects.isNull(userId)) {
            return;
        }
        SessionSnapshot snap = readSessionSnapshot(tokenValue, userId);
        String ip = (Objects.isNull((RequestContext.getClientIp())) || (RequestContext.getClientIp()).isEmpty() ? null : (RequestContext.getClientIp()));
        String ua = (Objects.isNull((RequestContext.getUserAgent())) || (RequestContext.getUserAgent()).isEmpty() ? null : (RequestContext.getUserAgent()));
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
            if ((StringUtils.hasText(tokenValue))) {
                session = cn.dev33.satoken.stp.StpUtil.getTokenSessionByToken(tokenValue);
            }
            if (Objects.isNull(session)) {
                session = cn.dev33.satoken.stp.StpUtil.getTokenSession();
            }
            if (Objects.nonNull(session)) {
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
        if ((!StringUtils.hasText(username))) {
            try {
                var user = authProvider.findByUserId(userId);
                if (Objects.nonNull(user)) {
                    username = (Objects.isNull((user.username())) || (user.username()).isEmpty() ? null : (user.username()));
                }
            } catch (Exception ignored) {
                // ignore
            }
        }
        return new SessionSnapshot(tenantId, username, grantType, clientId, clientType);
    }

    @Nullable
    private static Long toLong(@Nullable Object raw) {
        if (Objects.isNull(raw)) {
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
        if (Objects.isNull(raw)) {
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
        if (Objects.isNull(raw)) {
            return null;
        }
        return (Objects.isNull((String.valueOf(raw).trim())) || (String.valueOf(raw).trim()).isEmpty() ? null : (String.valueOf(raw).trim()));
    }

    private void safeFire(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("[scorpio] 认证事件转发异常（已吞并，防中断登录链路）：{}", ex.getMessage(), ex);
        }
    }

    private static String emptyToNull(String value) {
        return Objects.isNull(value) || value.isEmpty() || "null".equals(value) ? null : value;
    }
}
