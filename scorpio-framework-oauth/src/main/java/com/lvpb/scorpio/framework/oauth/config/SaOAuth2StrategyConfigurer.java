package com.lvpb.scorpio.framework.oauth.config;

import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * OAuth2 Strategy（官方基线 + 前后端分离）。
 *
 * <ul>
 *   <li>会话互通：{@code createAccessToken} → 当前会话 token
 *       （<a href="https://sa-token.com/oauth2/oauth2-interworking.html">oauth2-interworking</a>）</li>
 *   <li>H5：未登录 / 需确认返回 JSON，不渲染服务端 HTML
 *       （<a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>）</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Slf4j
public class SaOAuth2StrategyConfigurer {

    public SaOAuth2StrategyConfigurer() {
        SaOAuth2Strategy.instance.createAccessToken = (clientId, loginId, scopes) -> {
            Object current = StpUtil.getLoginIdDefaultNull();
            if (ObjectUtil.isNotNull(current)
                    && StrUtil.equals(String.valueOf(current), String.valueOf(loginId))) {
                return Optional.ofNullable(StpUtil.getTokenValue())
                        .filter(StrUtil::isNotBlank)
                        .orElseGet(() -> StpUtil.getOrCreateLoginSession(loginId));
            }
            return StpUtil.getOrCreateLoginSession(loginId);
        };

        // H5：登录在业务侧完成（AuthSession.login），不走 /oauth2/doLogin
        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) ->
                SaResult.error("请先业务登录，再调用 /oauth2/getRedirectUri");

        SaOAuth2Strategy.instance.notLoginView = () -> SaResult.get(401, "need login", null);
        SaOAuth2Strategy.instance.confirmView = (clientId, scopes) ->
                SaResult.get(411, "need confirm", null);

        log.info("[scorpio][oauth] Strategy：会话互通 + H5 JSON");
    }
}
