package com.lvpb.scorpio.framework.oauth.config;

import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * OAuth2 Strategy：会话互通（官方
 * <a href="https://sa-token.com/oauth2/oauth2-interworking.html">oauth2-interworking</a>）。
 *
 * <p>前后端分离主路径见
 * <a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>：
 * 业务先 {@code AuthSession.login}，再 {@code POST /oauth2/getRedirectUri}。
 * 本配置不再提供服务端 HTML 登录页。</p>
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Slf4j
public class SaOAuth2StrategyConfigurer {

    public SaOAuth2StrategyConfigurer() {
        // access_token 与登录会话 token 互通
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

        // H5 分离：登录在业务前端完成，不走 /oauth2/doLogin HTML
        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) -> SaResult.error(
                "请使用前后端分离登录（业务验身后 AuthSession.login），再调用 /oauth2/getRedirectUri");

        SaOAuth2Strategy.instance.notLoginView = () -> SaResult.get(401, "need login", null);
        SaOAuth2Strategy.instance.confirmView = (clientId, scopes) -> SaResult.get(411, "need confirm", null);

        log.info("[scorpio][oauth] Strategy 已配置：会话互通 + H5（无服务端登录页）");
    }
}
