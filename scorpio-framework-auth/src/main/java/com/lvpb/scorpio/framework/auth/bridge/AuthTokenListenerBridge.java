package com.lvpb.scorpio.framework.auth.bridge;

import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.spi.AuthProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;

/**
 * Sa-Token 全局侦听器→四生命周期事件桥（17 号规格 Q-A03②——六桥之一）
 *
 * <p>Sa-Token 的 doLogin/doLogout/doKickout/doLogoutByLoginId 回调
 * → 转发 scorpio 四事件（业务订阅式记录审计日志——与 tenant 事件同模式）。
 * grant 路径经 StpUtil.login 底层触发——本桥零额外代码贯通。</p>
 *
 * @author lvpb
 */
@Slf4j
public class AuthTokenListenerBridge implements SaTokenListener {

    private final ApplicationEventPublisher eventPublisher;
    private final AuthProvider authProvider;

    /**
     * 构造注入。
     *
     * @param eventPublisher 事件发布器
     * @param authProvider   用户 SPI（审计回调）
     */
    public AuthTokenListenerBridge(ApplicationEventPublisher eventPublisher, AuthProvider authProvider) {
        this.eventPublisher = eventPublisher;
        this.authProvider = authProvider;
    }

    /**
     * 登录成功→LoginSuccessEvent。
     */
    @Override
    public void doLogin(String loginType, Object loginId, String tokenValue, SaLoginParameter loginModel) {
        String compositeId = String.valueOf(loginId);
        Long userId = CompositeLoginId.parseUserIdSafely(compositeId);
        Long tenantId = parseTenantIdSafe(compositeId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        String ip = String.valueOf(ObjectUtil.defaultIfNull(loginModel.getExtra("ip"), ""));
        String ua = String.valueOf(ObjectUtil.defaultIfNull(loginModel.getExtra("userAgent"), ""));
        String grantType = String.valueOf(ObjectUtil.defaultIfNull(loginModel.getExtra("grantType"), ""));
        String username = String.valueOf(ObjectUtil.defaultIfNull(loginModel.getExtra("username"), ""));
        // 官方 global-listener 3.3 纪律：侦听器异常会中断 Sa-Token 登录流程——
        // 事件转发与 SPI 审计回调均须吞并异常，防业务订阅者炸登录链路
        safeFire(() -> eventPublisher.publishEvent(
                new AuthLoginSuccessEvent(
                        this, userId, tenantId, grantType, ip, ua, tokenValue, StrUtil.emptyToNull(username))));
        safeFire(() -> authProvider.onLoginSuccess(userId, grantType, ip, ua));
    }

    /**
     * 注销→LogoutEvent。
     */
    @Override
    public void doLogout(String loginType, Object loginId, String tokenValue) {
        String compositeId = String.valueOf(loginId);
        Long userId = CompositeLoginId.parseUserIdSafely(compositeId);
        if (ObjectUtil.isNotNull(userId)) {
            safeFire(() -> eventPublisher.publishEvent(
                    new AuthUserLogoutEvent(
                            this, userId, parseTenantIdSafe(compositeId), null, null, null, tokenValue)));
        }
    }

    /**
     * 踢下线→KickoutEvent。
     */
    @Override
    public void doKickout(String loginType, Object loginId, String tokenValue) {
        String compositeId = String.valueOf(loginId);
        Long userId = CompositeLoginId.parseUserIdSafely(compositeId);
        if (ObjectUtil.isNotNull(userId)) {
            safeFire(() -> eventPublisher.publishEvent(
                    new AuthUserKickoutEvent(
                            this, userId, parseTenantIdSafe(compositeId), null, null, null, tokenValue)));
        }
    }

    /**
     * 顶人下线（同端互斥挤下线——同 Kickout 语义）。
     */
    @Override
    public void doReplaced(String loginType, Object loginId, String tokenValue) {
        doKickout(loginType, loginId, tokenValue);
    }

    /**
     * 按账号注销。
     */
    // (非 1.46 抽象方法——保留兼容)
    public void doLogoutByLoginId(String loginType, Object loginId, String device) {
        doLogout(loginType, loginId, null);
    }

    /**
     * 会话续签（无事件——内部续约）。
     */
    @Override
    public void doRenewTimeout(String loginType, Object loginId, String tokenValue, long timeout) {
    }

    @Override
    public void doLogoutSession(String loginType) {
    }

    /**
     * 账号封禁。
     */
    @Override
    public void doDisable(String loginType, Object loginId, String service, int level, long disableTime) {
    }

    /**
     * 解除封禁。
     */
    @Override
    public void doUntieDisable(String loginType, Object loginId, String service) {
    }

    /**
     * 开启二级认证。
     */
    @Override
    public void doOpenSafe(String loginType, String service, String tokenValue, long safeTime) {
    }

    /**
     * 关闭二级认证。
     */
    @Override
    public void doCloseSafe(String loginType, String service, String tokenValue) {
    }

    /**
     * 创建 Session。
     */
    @Override
    public void doCreateSession(String loginType) {
    }



    /**
     * 安全解析租户段。
     */
    private Long parseTenantIdSafe(String compositeId) {
        try {
            return CompositeLoginId.parseTenantId(compositeId);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 安全事件转发（官方 global-listener 3.3 纪律：侦听器异常会中断 Sa-Token 登录
     * 流程——发布器/SPI 回调必须包裹 try-catch）。业务订阅者异常只记录不上抛。
     *
     * @param action 事件转发动作
     */
    private void safeFire(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("[scorpio] 认证事件转发异常（已吞并，防中断登录链路）：{}", ex.getMessage(), ex);
        }
    }
}
