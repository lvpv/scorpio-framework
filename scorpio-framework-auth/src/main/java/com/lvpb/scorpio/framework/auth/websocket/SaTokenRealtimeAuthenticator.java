package com.lvpb.scorpio.framework.auth.websocket;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.TokenSessionAttrs;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Sa-Token 版 {@link RealtimeAuthenticator}。Token 校验走 StpUtil，不把 sa-token
 * 写进 websocket 模块。
 *
 * <p>{@link RealtimePrincipal#sessionId()} 承载 Sa-Token 令牌值，供 {@link #checkAlive} 复查。</p>
 *
 * @author lvpb
 */
public class SaTokenRealtimeAuthenticator implements RealtimeAuthenticator {

    @Override
    public @Nullable RealtimePrincipal authenticate(String token, String clientCode) {
        if (StrUtil.isBlank(token)) {
            return null;
        }
        try {
            Object loginId = StpUtil.getLoginIdByToken(token);
            Long userId = LoginIds.parseUserId(loginId);
            if (ObjectUtil.isNull(userId)) {
                return null;
            }
            SaSession session = StpUtil.getTokenSessionByToken(token);
            Long tenantId = TokenSessionAttrs.tenantId(session);
            if (ObjectUtil.isNull(tenantId)) {
                return null;
            }
            String username = ObjectUtil.defaultIfNull(TokenSessionAttrs.username(session), "");
            String client = StrUtil.blankToDefault(clientCode, "unknown");
            return new RealtimePrincipal(tenantId, userId, username, client, token, Set.of());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Override
    public boolean checkAlive(RealtimePrincipal principal) {
        if (principal == null || StrUtil.isBlank(principal.sessionId())) {
            return false;
        }
        try {
            return ObjectUtil.isNotNull(StpUtil.getLoginIdByToken(principal.sessionId()));
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
