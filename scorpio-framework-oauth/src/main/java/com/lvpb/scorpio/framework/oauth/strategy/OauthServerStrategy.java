package com.lvpb.scorpio.framework.oauth.strategy;

import cn.dev33.satoken.oauth2.data.model.RefreshTokenModel;
import cn.dev33.satoken.oauth2.function.strategy.SaOAuth2ScopeWorkAccessTokenFunction;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthExceptionCode;
import com.lvpb.scorpio.framework.oauth.session.OauthRefreshContext;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;

/**
 * 开放协议 Strategy：H5 ActionResult + AT↔Sa 会话互通。
 *
 * <p>登录：AT 值 = 当前会话 token；刷新：强制新会话 token（旧票保留至自然过期）。</p>
 *
 * @author lvpb
 * @since 2026-12-07
 * @see <a href="https://sa-token.com/oauth2/oauth2-interworking.html">oauth2-interworking</a>
 */
@Slf4j
public class OauthServerStrategy {

    /**
     * 装配官方 Strategy 钩子（构造即生效，单例 Bean）。
     *
     * @param oauthSessionService 第一方会话服务
     */
    public OauthServerStrategy(@NonNull OauthSessionService oauthSessionService) {
        SaOAuth2Strategy.instance.createAccessToken = (clientId, loginId, scopes) -> {
            RefreshTokenModel refresh = OauthRefreshContext.current();
            if (ObjectUtil.isNotNull(refresh)) {
                return oauthSessionService.establishSessionForRefresh(refresh);
            }
            Object current = StpUtil.getLoginIdDefaultNull();
            if (ObjectUtil.isNotNull(current)
                    && StrUtil.equals(String.valueOf(current), String.valueOf(loginId))) {
                return Optional.ofNullable(StpUtil.getTokenValue())
                        .filter(StrUtil::isNotBlank)
                        .orElseGet(() -> StpUtil.getOrCreateLoginSession(loginId));
            }
            return StpUtil.getOrCreateLoginSession(loginId);
        };

        SaOAuth2ScopeWorkAccessTokenFunction previousWork = SaOAuth2Strategy.instance.workAccessTokenByScope;
        SaOAuth2Strategy.instance.workAccessTokenByScope = at -> {
            SessionAlignedAccessToken.alignToCurrentSession(at);
            previousWork.accept(at);
        };

        SaOAuth2ScopeWorkAccessTokenFunction previousRefresh =
                SaOAuth2Strategy.instance.refreshAccessTokenWorkByScope;
        SaOAuth2Strategy.instance.refreshAccessTokenWorkByScope = at -> {
            SessionAlignedAccessToken.alignToCurrentSession(at);
            previousRefresh.accept(at);
            oauthSessionService.bindRefreshToken(at);
        };

        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) ->
                ActionResult.error(
                        OauthExceptionCode.AUTHORIZE_NEED_LOGIN.code(),
                        "请先 POST /oauth2/token 登录，再调用 " + OauthConstants.Path.GET_REDIRECT_URI);

        SaOAuth2Strategy.instance.notLoginView =
                () -> ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_LOGIN);
        SaOAuth2Strategy.instance.confirmView = (clientId, scopes) ->
                ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_CONFIRM);

        log.info("[scorpio][oauth] Strategy 已装配（Sa≡AT、refresh 新值）");
    }
}
