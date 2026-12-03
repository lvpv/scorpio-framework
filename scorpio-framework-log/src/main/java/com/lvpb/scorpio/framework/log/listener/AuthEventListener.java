package com.lvpb.scorpio.framework.log.listener;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.event.AuthLoginFailureEvent;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.aspect.LogRequestCollector;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.LoginType;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 登录日志事件监听器（39 号 Q5——auth 四事件，不绑 SaTokenListener 决策⑤兑现）。
 *
 * <p>事件载荷缺 IP/UA 时回填当前 {@link HttpServletRequest}（登录入口漏传时的兜底）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class AuthEventListener {

    private final ScorpioLogProperties properties;
    private final LogDeliveryRouter router;

    /**
     * 构造注入。
     *
     * @param properties 配置面（login 段开关与投递）
     * @param router     投递路由器
     */
    public AuthEventListener(ScorpioLogProperties properties, LogDeliveryRouter router) {
        this.properties = properties;
        this.router = router;
    }

    /**
     * 登录成功 → LOGIN。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onLoginSuccess(AuthLoginSuccessEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(), LoginType.LOGIN, true,
                event.getUsername(), null, null);
    }

    /**
     * 登录失败 → LOGIN_FAILED。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onLoginFailure(AuthLoginFailureEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(),
                LoginType.LOGIN_FAILED, false, event.getUsername(), event.getFailureCode(),
                event.getFailureReason());
    }

    /**
     * 登出 → LOGOUT。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onLogout(AuthUserLogoutEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(), LoginType.LOGOUT, true,
                null, null, null);
    }

    /**
     * 顶下线 → KICKOUT。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onKickout(AuthUserKickoutEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(), LoginType.KICKOUT, true,
                null, null, null);
    }

    /**
     * 统一落日志。
     */
    private void record(@Nullable Long userId, @Nullable Long tenantId,
                        @Nullable String ip, @Nullable String userAgent,
                        LoginType loginType, boolean success,
                        @Nullable String eventUsername,
                        @Nullable String failureCode,
                        @Nullable String failureReason) {
        if (!properties.getLogin().isEnabled()) {
            return;
        }
        try {
            HttpServletRequest request = currentRequest();
            String resolvedIp = firstNonBlank(ip,
                    Optional.ofNullable(request).map(AuthEventListener::clientIp).orElse(null));
            String resolvedUa = firstNonBlank(userAgent,
                    Optional.ofNullable(request).map(r -> r.getHeader("User-Agent")).orElse(null));
            String clientCode = Optional.ofNullable(request)
                    .map(r -> StrUtil.emptyToNull(r.getHeader("X-Client-Code")))
                    .orElse(null);
            String ua = StrUtil.nullToEmpty(resolvedUa);
            UserInfo user = UserContext.getUser();
            LoginLogEntry entry = new LoginLogEntry(
                    null,
                    tenantId,
                    userId,
                    StrUtil.isNotBlank(eventUsername) ? eventUsername
                            : (ObjectUtil.isNotNull(user) ? user.getUsername() : null),
                    loginType.name(),
                    success,
                    failureCode,
                    failureReason,
                    StrUtil.emptyToNull(resolvedIp),
                    StrUtil.emptyToNull(LogRequestCollector.locate(resolvedIp)),
                    parseBrowser(ua),
                    parseOs(ua),
                    StrUtil.emptyToNull(ua),
                    clientCode,
                    StrUtil.nullToEmpty(TraceContext.getTraceId()).isEmpty() ? null : TraceContext.getTraceId(),
                    LocalDateTime.now());
            router.route(LogDeliveryMode.valueOf(properties.getLogin().getDelivery()))
                    .deliver(entry);
        } catch (Exception e) {
            log.error("[scorpio][log] 登录日志投递失败（不阻断认证主流程——type: {}）: {}", loginType, e.getMessage(), e);
        }
    }

    private static @Nullable HttpServletRequest currentRequest() {
        try {
            var attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes servletAttrs) {
                return servletAttrs.getRequest();
            }
        } catch (IllegalStateException ignored) {
            // 非请求线程
        }
        return null;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StrUtil.isNotBlank(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StrUtil.isNotBlank(realIp)) {
            return realIp.trim();
        }
        return StrUtil.nullToEmpty(request.getRemoteAddr());
    }

    private static @Nullable String firstNonBlank(@Nullable String primary, @Nullable String fallback) {
        if (StrUtil.isNotBlank(primary)) {
            return primary.trim();
        }
        if (StrUtil.isNotBlank(fallback)) {
            return fallback.trim();
        }
        return null;
    }

    /**
     * 轻量浏览器判定。
     */
    private String parseBrowser(String ua) {
        if (StrUtil.isBlank(ua)) {
            return null;
        }
        String lower = ua.toLowerCase(java.util.Locale.ROOT);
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

    /**
     * 轻量操作系统判定。
     */
    private String parseOs(String ua) {
        if (StrUtil.isBlank(ua)) {
            return null;
        }
        String lower = ua.toLowerCase(java.util.Locale.ROOT);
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
