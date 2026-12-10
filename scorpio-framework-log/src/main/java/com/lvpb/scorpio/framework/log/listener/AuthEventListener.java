package com.lvpb.scorpio.framework.log.listener;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.event.AuthLoginFailureEvent;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.aspect.LogRequestCollector;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.delivery.LogDelivery;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.LoginType;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * 登录日志：监听 auth 会话事件并投递 {@link LoginLogEntry}。
 *
 * <p>无 mq 时依赖 {@code ApplicationEventPublisher} 本地投递（见 auth
 * {@code AuthDomainEventPublisher}）；监听失败不阻断登录主流程。</p>
 */
@Slf4j
public class AuthEventListener {

    private final ScorpioLogProperties properties;
    private final LogDeliveryRouter router;

    public AuthEventListener(ScorpioLogProperties properties, LogDeliveryRouter router) {
        this.properties = properties;
        this.router = router;
    }

    @org.springframework.context.event.EventListener
    public void onLoginSuccess(AuthLoginSuccessEvent event) {
        record(
                event.getSessionUserId(),
                event.getSessionTenantId(),
                event.getUsername(),
                event.getIp(),
                event.getUserAgent(),
                LoginType.LOGIN,
                true,
                null,
                null,
                event.getGrantType(),
                event.getClientId(),
                event.getClientType());
    }

    @org.springframework.context.event.EventListener
    public void onLoginFailure(AuthLoginFailureEvent event) {
        record(
                event.getSessionUserId(),
                event.getSessionTenantId(),
                event.getUsername(),
                event.getIp(),
                event.getUserAgent(),
                LoginType.LOGIN_FAILED,
                false,
                event.getFailureCode(),
                event.getFailureReason(),
                event.getGrantType(),
                event.getClientId(),
                event.getClientType());
    }

    @org.springframework.context.event.EventListener
    public void onLogout(AuthUserLogoutEvent event) {
        // 登出日志默认关闭；系统配置 audit.login.record-logout=true 时才记录
        if (!properties.getLogin().isRecordLogout()) {
            return;
        }
        record(
                event.getSessionUserId(),
                event.getSessionTenantId(),
                event.getUsername(),
                event.getIp(),
                event.getUserAgent(),
                LoginType.LOGOUT,
                true,
                null,
                null,
                event.getGrantType(),
                event.getClientId(),
                event.getClientType());
    }

    @org.springframework.context.event.EventListener
    public void onKickout(AuthUserKickoutEvent event) {
        record(
                event.getSessionUserId(),
                event.getSessionTenantId(),
                event.getUsername(),
                event.getIp(),
                event.getUserAgent(),
                LoginType.KICKOUT,
                true,
                null,
                null,
                event.getGrantType(),
                event.getClientId(),
                event.getClientType());
    }

    @org.springframework.context.event.EventListener
    public void onReplaced(AuthUserReplacedEvent event) {
        record(
                event.getSessionUserId(),
                event.getSessionTenantId(),
                event.getUsername(),
                event.getIp(),
                event.getUserAgent(),
                LoginType.KICKOUT,
                true,
                null,
                null,
                event.getGrantType(),
                event.getClientId(),
                event.getClientType());
    }

    private void record(
            @Nullable Long userId,
            @Nullable Long tenantId,
            @Nullable String eventUsername,
            @Nullable String ip,
            @Nullable String userAgent,
            LoginType loginType,
            boolean success,
            @Nullable String failureCode,
            @Nullable String failureReason,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType) {
        if (!properties.getLogin().isEnabled()) {
            return;
        }
        try {
            UserInfo user = UserContext.getUser();
            String ua = StrUtil.nullToEmpty(userAgent);
            String clientIp = StrUtil.blankToDefault(ip, RequestContext.getClientIp());
            clientIp = StrUtil.emptyToNull(StrUtil.trim(clientIp));
            String resolvedUa = StrUtil.blankToDefault(ua, RequestContext.getUserAgent());
            resolvedUa = StrUtil.emptyToNull(StrUtil.trim(resolvedUa));
            LoginLogEntry entry = new LoginLogEntry(
                    null,
                    tenantId,
                    userId,
                    StrUtil.isNotBlank(eventUsername)
                            ? eventUsername
                            : (ObjectUtil.isNotNull(user) ? user.getUsername() : null),
                    loginType.name(),
                    success,
                    StrUtil.emptyToNull(failureCode),
                    StrUtil.emptyToNull(failureReason),
                    clientIp,
                    LogRequestCollector.locate(clientIp),
                    parseBrowser(StrUtil.nullToEmpty(resolvedUa)),
                    parseOs(StrUtil.nullToEmpty(resolvedUa)),
                    resolvedUa,
                    StrUtil.emptyToNull(clientId),
                    StrUtil.emptyToNull(clientType),
                    null,
                    StrUtil.emptyToNull(grantType),
                    StrUtil.emptyToNull(TraceContext.getTraceId()),
                    LocalDateTime.now());
            LogDelivery delivery = router.route(LogDeliveryMode.valueOf(properties.getLogin().getDelivery()));
            if (ObjectUtil.isNull(delivery)) {
                log.warn("[scorpio][log] 登录日志无可用投递器，丢弃 type={}", loginType);
                return;
            }
            delivery.deliver(entry);
        } catch (Exception e) {
            log.error("[scorpio][log] 登录日志投递失败（不阻断认证——type: {}）: {}",
                    loginType, e.getMessage(), e);
        }
    }

    private static @Nullable String parseBrowser(String ua) {
        if (StrUtil.isBlank(ua)) {
            return null;
        }
        String lower = ua.toLowerCase(Locale.ROOT);
        if (lower.contains("edg/")) {
            return "Edge";
        }
        if (lower.contains("chrome") && !lower.contains("chromium")) {
            return "Chrome";
        }
        if (lower.contains("firefox")) {
            return "Firefox";
        }
        if (lower.contains("safari") && !lower.contains("chrome")) {
            return "Safari";
        }
        if (lower.contains("micromessenger")) {
            return "WeChat";
        }
        return "Other";
    }

    private static @Nullable String parseOs(String ua) {
        if (StrUtil.isBlank(ua)) {
            return null;
        }
        String lower = ua.toLowerCase(Locale.ROOT);
        if (lower.contains("windows")) {
            return "Windows";
        }
        if (lower.contains("mac os") || lower.contains("macintosh")) {
            return "macOS";
        }
        if (lower.contains("android")) {
            return "Android";
        }
        if (lower.contains("iphone") || lower.contains("ipad")) {
            return "iOS";
        }
        if (lower.contains("linux")) {
            return "Linux";
        }
        return "Other";
    }
}
