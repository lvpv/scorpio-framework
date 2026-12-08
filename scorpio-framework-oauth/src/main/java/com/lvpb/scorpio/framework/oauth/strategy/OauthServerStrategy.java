package com.lvpb.scorpio.framework.oauth.strategy;

import cn.dev33.satoken.oauth2.function.strategy.SaOAuth2ScopeWorkAccessTokenFunction;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthExceptionCode;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

/**
 * 开放协议 Strategy：H5 ActionResult 提示 + 授权码/第一方 AT 与 Sa 会话互通。
 *
 * @see <a href="https://sa-token.com/oauth2/oauth2-interworking.html">oauth2-interworking</a>
 * @see <a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>
 */
@Slf4j
public class OauthServerStrategy {

    public OauthServerStrategy() {
        // AT 值 = 当前 Sa-Token 会话 token（一套票）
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

        SaOAuth2ScopeWorkAccessTokenFunction previous = SaOAuth2Strategy.instance.workAccessTokenByScope;
        SaOAuth2Strategy.instance.workAccessTokenByScope = at -> {
            SessionAlignedAccessToken.alignToCurrentSession(at);
            previous.accept(at);
        };

        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) ->
                ActionResult.error(
                        OauthExceptionCode.AUTHORIZE_NEED_LOGIN.code(),
                        "请先 POST /oauth2/token 登录，再调用 " + OauthConstants.Path.GET_REDIRECT_URI);

        // 误打 /oauth2/authorize 时与 getRedirectUri 同码，便于前端统一处理
        SaOAuth2Strategy.instance.notLoginView =
                () -> ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_LOGIN);
        SaOAuth2Strategy.instance.confirmView = (clientId, scopes) ->
                ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_CONFIRM);

        log.info("[scorpio][oauth] 协议 Strategy 已装配（ActionResult 授权码 + AT↔会话互通）");
    }
}
