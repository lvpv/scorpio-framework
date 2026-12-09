package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.consts.SaOAuth2Consts;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.RefreshTokenModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2RefreshTokenException;
import cn.dev33.satoken.oauth2.granttype.handler.RefreshTokenGrantTypeHandler;
import com.lvpb.scorpio.framework.oauth.session.OauthRefreshContext;
import java.util.List;
import java.util.Objects;

/**
 * 覆盖官方 refresh_token：换票前写入 {@link OauthRefreshContext}，强制新建 Sa≡AT。
 * refresh_token 绑定由 Strategy.refreshAccessTokenWorkByScope 完成。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class RefreshTokenGrantHandler extends RefreshTokenGrantTypeHandler {

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String refreshToken = request.getParamNotNull(SaOAuth2Consts.Param.refresh_token);
        RefreshTokenModel refreshTokenModel = SaOAuth2Manager.getDao().getRefreshToken(refreshToken);
        SaOAuth2RefreshTokenException.throwBy(
                Objects.isNull(refreshTokenModel), "无效refresh_token: " + refreshToken, refreshToken, 30111);
        try {
            OauthRefreshContext.begin(refreshTokenModel);
            return super.getAccessToken(request, clientId, scopes);
        } finally {
            OauthRefreshContext.clear();
        }
    }
}
