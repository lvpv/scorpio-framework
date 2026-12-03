package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.model.SaCheckTicketResult;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.bridge.PermissionBridge;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.sso.session.SsoClientSessionKeys;
import java.util.HashSet;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * SSO Client 票据登录共用逻辑（协议 redirect 与 H5 doLoginByTicket 同路径）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
public final class SsoClientTicketLogin {

    private SsoClientTicketLogin() {
    }

    /**
     * 按校验结果完成本端登录 + Session 预载，返回本端 token。
     *
     * @param ctr              checkTicket 结果
     * @param authProvider     可空
     * @param authProperties   可空
     * @return 本端 access token
     */
    public static String login(
            SaCheckTicketResult ctr,
            @Nullable AuthProvider authProvider,
            @Nullable ScorpioAuthProperties authProperties) {
        String loginId = String.valueOf(ctr.loginId);
        long timeout = ObjectUtil.defaultIfNull(ctr.remainTokenTimeout, -1L);
        StpUtil.login(ctr.loginId, new SaLoginParameter()
                .setTimeout(timeout)
                .setDeviceId(ctr.deviceId));

        var tokenSession = StpUtil.getTokenSession();
        Long userId = CompositeLoginId.parseUserIdSafely(loginId);
        if (ObjectUtil.isNotNull(userId)) {
            Long tenantId = CompositeLoginId.parseTenantId(loginId);
            tokenSession.set("userId", userId);
            tokenSession.set("tenantId", tenantId);
            TenantContext.setTenantId(tenantId);
        } else {
            log.warn("[scorpio] sso client 票据登录 loginId 非复合格式，Session 身份预载降级跳过");
        }
        if (StrUtil.isNotBlank(ctr.tokenValue)) {
            tokenSession.set(SsoClientSessionKeys.CENTER_TOKEN, ctr.tokenValue);
        }
        preloadPermissions(loginId, userId, authProvider, authProperties, tokenSession);
        log.info("[scorpio] sso client 票据登录成功: loginId={}, userId={}", loginId, userId);
        return StpUtil.getTokenValue();
    }

    private static void preloadPermissions(
            String loginId,
            @Nullable Long userId,
            @Nullable AuthProvider authProvider,
            @Nullable ScorpioAuthProperties authProperties,
            cn.dev33.satoken.session.SaSession tokenSession) {
        if (ObjectUtil.isNull(authProvider) || ObjectUtil.isNull(userId)) {
            return;
        }
        AuthUser user = authProvider.findByUserId(userId);
        if (ObjectUtil.isNotNull(user) && StrUtil.isNotBlank(user.username())) {
            tokenSession.set("username", user.username());
        }
        if (ObjectUtil.isNull(authProperties)
                || authProperties.getPermissionSource() != ScorpioAuthProperties.PermissionSource.session) {
            return;
        }
        var saSession = StpUtil.getSessionByLoginId(loginId);
        saSession.set(PermissionBridge.SESSION_PERMISSION_KEY,
                new HashSet<>(authProvider.findPermissions(userId)));
        saSession.set(PermissionBridge.SESSION_ROLE_KEY,
                new HashSet<>(authProvider.findRoles(userId)));
    }
}
