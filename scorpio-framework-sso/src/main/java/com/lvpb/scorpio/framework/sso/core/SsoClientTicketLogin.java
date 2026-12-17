package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.SaSsoManager;
import cn.dev33.satoken.sso.config.SaSsoClientConfig;
import cn.dev33.satoken.sso.model.SaCheckTicketResult;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.SessionLoginRequest;
import com.lvpb.scorpio.framework.auth.session.SessionToken;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.session.SsoClientSessionKeys;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * SSO Client 票据登录共用逻辑（协议 redirect 与 H5 doLoginByTicket 同路径）。
 *
 * <p>验票后委托 {@link AuthSession} 建本端会话（{@code loginId = userId}）；
 * 再写入 {@link SsoClientSessionKeys#CENTER_TOKEN} / {@link SsoClientSessionKeys#DEVICE_ID}
 * 并刷新权限缓存（被纳管端 AuthProvider 常依赖 centerToken 回源 IdP）。</p>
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
     * @param ctr          checkTicket 结果（含可选 {@code deviceId}）
     * @param authSession  会话能力（硬依赖；缺席则失败）
     * @param authProvider 可空（仅用于预填 username）
     * @return 本端 access token
     */
    public static String login(
            @NonNull SaCheckTicketResult ctr,
            @Nullable AuthSession authSession,
            @Nullable AuthProvider authProvider) {
        if (Objects.isNull((authSession))) {
            throw new BusinessException(
                    CoreExceptionCode.MIDDLEWARE_UNAVAILABLE,
                    "SSO Client 票据登录需要 AuthSession（请引入 scorpio-framework-auth）",
                    null);
        }
        Long userId = LoginIds.parseUserId(ctr.loginId);
        if (Objects.isNull((userId))) {
            throw new BusinessException(
                    CoreExceptionCode.TOKEN_INVALID,
                    "SSO 票据 loginId 非法：" + ctr.loginId,
                    null);
        }

        String username = null;
        if (Objects.nonNull((authProvider))) {
            AuthUser user = authProvider.findByUserId(userId);
            if (Objects.nonNull((user)) && (StringUtils.hasText((user.username())))) {
                username = user.username();
            }
        }

        Long timeout = ctr.remainTokenTimeout;
        if (Objects.isNull((timeout)) || timeout == 0L) {
            timeout = null;
        }

        String clientId = resolveClientId();
        String deviceId = (!StringUtils.hasText((ctr.deviceId)) ? null : (ctr.deviceId));
        SessionToken session = authSession.login(new SessionLoginRequest(
                userId,
                null,
                clientId,
                ClientType.ADMIN_WEB,
                null,
                null,
                username,
                SsoConstants.GRANT_TYPE_SSO_TICKET,
                null,
                null,
                null,
                timeout,
                deviceId,
                null));

        var tokenSession = StpUtil.getTokenSession();
        if ((StringUtils.hasText((ctr.tokenValue)))) {
            tokenSession.set(SsoClientSessionKeys.CENTER_TOKEN, ctr.tokenValue);
            // 权限回源常依赖 centerToken——登录期首轮预载可能空载，补一次
            authSession.refreshPermissions(userId);
        }
        if ((StringUtils.hasText((deviceId)))) {
            tokenSession.set(SsoClientSessionKeys.DEVICE_ID, deviceId);
        }

        log.info("{} client 票据登录成功: userId={}, clientId={}, deviceId={}",
                SsoConstants.LOG_PREFIX, userId, clientId, deviceId);
        return session.tokenValue();
    }

    @Nullable
    private static String resolveClientId() {
        try {
            SaSsoClientConfig cfg = SaSsoManager.getClientConfig();
            if (Objects.isNull((cfg))) {
                return null;
            }
            return (!StringUtils.hasText((cfg.getClient())) ? null : (cfg.getClient()));
        } catch (Exception e) {
            return null;
        }
    }
}
