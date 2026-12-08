package com.lvpb.scorpio.framework.oauth.strategy;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * 授权码互通：签发 AT 时用当前会话 TTL 对齐过期时间。
 */
public final class SessionAlignedAccessToken {

    private SessionAlignedAccessToken() {
    }

    public static void alignToCurrentSession(@Nullable AccessTokenModel accessTokenModel) {
        if (accessTokenModel == null || accessTokenModel.loginId == null) {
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
            return;
        }
        if (ttlSeconds > 0L) {
            accessTokenModel.expiresTime = System.currentTimeMillis() + ttlSeconds * 1000L;
        }
    }
}
