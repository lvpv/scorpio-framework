package com.lvpb.scorpio.framework.oauth.strategy;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import org.jspecify.annotations.Nullable;

/**
 * 签发/刷新 AT 时：用当前 Sa 会话 TTL 对齐 {@code expiresTime}，并同步会话快照到 extra。
 *
 * @author lvpb
 * @since 2026-12-07
 */
public final class SessionAlignedAccessToken {

    private SessionAlignedAccessToken() {
    }

    /**
     * 对齐 AT 过期时间与会话快照；当前请求未登录或 loginId 不一致时跳过。
     */
    public static void alignToCurrentSession(@Nullable AccessTokenModel accessTokenModel) {
        if (ObjectUtil.isNull(accessTokenModel) || ObjectUtil.isNull(accessTokenModel.loginId)) {
            return;
        }
        Object current = StpUtil.getLoginIdDefaultNull();
        if (ObjectUtil.isNull(current)
                || !StrUtil.equals(String.valueOf(current), String.valueOf(accessTokenModel.loginId))) {
            return;
        }
        long ttlSeconds = StpUtil.getTokenTimeout();
        if (ttlSeconds == -2L) {
            return;
        }
        if (ttlSeconds == SaTokenDao.NEVER_EXPIRE) {
            accessTokenModel.expiresTime = SaTokenDao.NEVER_EXPIRE;
        } else if (ttlSeconds > 0L) {
            accessTokenModel.expiresTime = System.currentTimeMillis() + ttlSeconds * 1000L;
        }
        OauthSessionService.fillAccessTokenExtraFromSession(accessTokenModel);
    }
}
