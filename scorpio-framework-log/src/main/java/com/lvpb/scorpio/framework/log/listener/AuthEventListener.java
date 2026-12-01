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
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 登录日志事件监听器（39 号 Q5——auth 四事件，不绑 SaTokenListener 决策⑤兑现）。
 *
 * <p><b>在场装配</b>：auth optional 在场才注册（@ConditionalOnClass——
 * 装配层）；<b>异常语义</b>：监听方法 catch-all 吞异常记 ERROR——
 * 登录/登出主流程不可被日志失败炸（S-Degrade 家族：审计是增强非必需）。</p>
 *
 * <p><b>字段缺口登记</b>（Q5）：auth 四事件不携带 username 与
 * failureCode/failureReason——username 尽力取 UserContext（成功态有值），
 * 失败两字段恒 null 待 auth 事件演进（Replaced/Locked/Unlocked 同批缺口）。</p>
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
                event.getUsername());
    }

    /**
     * 登录失败 → LOGIN_FAILED。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onLoginFailure(AuthLoginFailureEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(),
                LoginType.LOGIN_FAILED, false);
    }

    /**
     * 登出 → LOGOUT。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onLogout(AuthUserLogoutEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(), LoginType.LOGOUT, true);
    }

    /**
     * 顶下线 → KICKOUT。
     *
     * @param event auth 事件
     */
    @org.springframework.context.event.EventListener
    public void onKickout(AuthUserKickoutEvent event) {
        record(event.getUserId(), event.getTenantId(), event.getIp(), event.getUserAgent(), LoginType.KICKOUT, true);
    }

    /**
     * 统一落日志（开关检查+16 字段构造+按 login.delivery 投递；吞异常不炸 auth）。
     */
    private void record(@Nullable Long userId, @Nullable Long tenantId,
                        @Nullable String ip, @Nullable String userAgent,
                        LoginType loginType, boolean success, @Nullable String eventUsername) {
        if (!properties.getLogin().isEnabled()) {
            return;
        }
        try {
            UserInfo user = UserContext.getUser();
            String ua = StrUtil.nullToEmpty(userAgent);
            LoginLogEntry entry = new LoginLogEntry(
                    null,
                    tenantId,
                    userId,
                    StrUtil.isNotBlank(eventUsername) ? eventUsername
                            : (ObjectUtil.isNotNull(user) ? user.getUsername() : null),
                    loginType.name(),
                    success,
                    null,
                    null,
                    ip,
                    LogRequestCollector.locate(ip),
                    parseBrowser(ua),
                    parseOs(ua),
                    StrUtil.emptyToNull(ua),
                    null,
                    StrUtil.nullToEmpty(TraceContext.getTraceId()).isEmpty() ? null : TraceContext.getTraceId(),
                    LocalDateTime.now());
            router.route(LogDeliveryMode.valueOf(properties.getLogin().getDelivery()))
                    .deliver(entry);
        } catch (Exception e) {
            log.error("[scorpio][log] 登录日志投递失败（不阻断认证主流程——type: {}）: {}", loginType, e.getMessage(), e);
        }
    }

    /**
     * 兼容重载（无事件 username 场景——登出/被踢尽力取 UserContext）。
     */
    private void record(@Nullable Long userId, @Nullable Long tenantId,
                        @Nullable String ip, @Nullable String userAgent,
                        LoginType loginType, boolean success) {
        record(userId, tenantId, ip, userAgent, loginType, success, null);
    }

    /**
     * 轻量浏览器判定（展示字段非审计事实——hutool-core 无 UserAgentUtil，
     * 不引 hutool-http 超依赖纪律；主流五家 contains 判定够用）。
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
     * 轻量操作系统判定（同上）。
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
