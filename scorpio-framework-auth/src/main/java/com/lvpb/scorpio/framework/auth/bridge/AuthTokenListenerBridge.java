package com.lvpb.scorpio.framework.auth.bridge;

import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 事件桥（17 号 Q-A03②——六桥之 SaTokenListener）。
 *
 * <p>Sa-Token 生命周期回调 → scorpio 领域事件 + AuthProvider 审计钩子。
 * 注销/踢人/顶人在 {@code doBefore*} 发事件（会话尚未清理，便于审计取上下文）；
 * {@code doLogout/doKickout/doReplaced} 不再重复发事件。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
@RequiredArgsConstructor
public class AuthTokenListenerBridge implements SaTokenListener {

    /** 事件发布器 */
    private final ApplicationEventPublisher eventPublisher;
    /** 用户 SPI（审计回调） */
    private final AuthProvider authProvider;

    /**
     * 登录成功。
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
        // 官方 global-listener 3.3：侦听器异常会中断登录——必须吞并
        safeFire(() -> eventPublisher.publishEvent(
                new AuthLoginSuccessEvent(
                        this, userId, tenantId, grantType, ip, ua, tokenValue, StrUtil.emptyToNull(username))));
        safeFire(() -> authProvider.onLoginSuccess(userId, grantType, ip, ua));
    }

    /**
     * 注销前（会话数据仍在——审计增强）。
     */
    @Override
    public void doBeforeLogout(String loginType, Object loginId, String tokenValue,
                               SaLogoutParameter logoutParameter) {
        publishLogout(loginId, tokenValue);
    }

    /**
     * 踢人前。
     */
    @Override
    public void doBeforeKickout(String loginType, Object loginId, String tokenValue,
                                SaLogoutParameter logoutParameter) {
        publishKickout(loginId, tokenValue);
    }

    /**
     * 顶人前。
     */
    @Override
    public void doBeforeReplaced(String loginType, Object loginId, String tokenValue,
                                 SaLogoutParameter logoutParameter) {
        publishKickout(loginId, tokenValue);
    }

    /**
     * 注销完成（事件已在 doBeforeLogout 发出）。
     */
    @Override
    public void doLogout(String loginType, Object loginId, String tokenValue) {
        // no-op：事件前移至 doBeforeLogout
    }

    /**
     * 踢人完成。
     */
    @Override
    public void doKickout(String loginType, Object loginId, String tokenValue) {
        // no-op：事件前移至 doBeforeKickout
    }

    /**
     * 顶人完成。
     */
    @Override
    public void doReplaced(String loginType, Object loginId, String tokenValue) {
        // no-op：事件前移至 doBeforeReplaced
    }

    /**
     * 按账号注销（兼容保留）。
     *
     * @param loginType 账号类型
     * @param loginId   登录 id
     * @param device    设备
     */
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
        String compositeId = String.valueOf(loginId);
        Long userId = CompositeLoginId.parseUserIdSafely(compositeId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        safeFire(() -> eventPublisher.publishEvent(
                new AuthUserLogoutEvent(
                        this, userId, parseTenantIdSafe(compositeId), null, null, null, tokenValue)));
    }

    private void publishKickout(Object loginId, String tokenValue) {
        String compositeId = String.valueOf(loginId);
        Long userId = CompositeLoginId.parseUserIdSafely(compositeId);
        if (ObjectUtil.isNull(userId)) {
            return;
        }
        safeFire(() -> eventPublisher.publishEvent(
                new AuthUserKickoutEvent(
                        this, userId, parseTenantIdSafe(compositeId), null, null, null, tokenValue)));
    }

    private Long parseTenantIdSafe(String compositeId) {
        try {
            return CompositeLoginId.parseTenantId(compositeId);
        } catch (Exception e) {
            return null;
        }
    }

    /**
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
