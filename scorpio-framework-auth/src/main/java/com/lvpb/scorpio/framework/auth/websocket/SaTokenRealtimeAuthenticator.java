package com.lvpb.scorpio.framework.auth.websocket;

import java.util.Objects;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.TokenSessionAttrs;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * Sa-Token 版 {@link RealtimeAuthenticator}。Token 校验走 StpUtil，不把 sa-token
 * 写进 websocket 模块。
 *
 * <p>{@link RealtimePrincipal#sessionId()} 承载 Sa-Token 令牌值，供 {@link #checkAlive} 复查。</p>
 *
 * @author lvpb
 * @since 2026-12-15
 */
public class SaTokenRealtimeAuthenticator implements RealtimeAuthenticator {

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param token 令牌
     * @param clientCode 客户端编码
     * @return 结果
     */
    @Override
    public @Nullable RealtimePrincipal authenticate(String token, String clientCode) {
        if ((!StringUtils.hasText(token))) {
            return null;
        }
        try {
            Object loginId = StpUtil.getLoginIdByToken(token);
            Long userId = LoginIds.parseUserId(loginId);
            if (Objects.isNull(userId)) {
                return null;
            }
            SaSession session = StpUtil.getTokenSessionByToken(token);
            Long tenantId = TokenSessionAttrs.tenantId(session);
            if (Objects.isNull(tenantId)) {
                return null;
            }
            String username = Objects.requireNonNullElse(TokenSessionAttrs.username(session), "");
            String client = (!StringUtils.hasText(clientCode) ? "unknown" : clientCode);
            return new RealtimePrincipal(tenantId, userId, username, client, token, Set.of());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param principal 主体
     * @return 是否成立
     */
    @Override
    public boolean checkAlive(RealtimePrincipal principal) {
        if (Objects.isNull(principal) || (!StringUtils.hasText(principal.sessionId()))) {
            return false;
        }
        try {
            return Objects.nonNull(StpUtil.getLoginIdByToken(principal.sessionId()));
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
