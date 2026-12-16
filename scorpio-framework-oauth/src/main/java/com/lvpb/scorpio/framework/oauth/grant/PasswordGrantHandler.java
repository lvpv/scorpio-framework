package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.PasswordGrantTypeHandler;
import cn.dev33.satoken.oauth2.granttype.handler.model.PasswordAuthResult;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.session.OauthTokenExtra;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * 官方 password：验身 + 建会话；父类签发 AT/RT 后绑定 refresh_token。
 *
 * @author lvpb
 * @since 2026-12-07
 */
public class PasswordGrantHandler extends PasswordGrantTypeHandler {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;

    public PasswordGrantHandler(
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService) {
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
    }

    @Override
    public PasswordAuthResult loginByUsernamePassword(String username, String password) {
        OauthAuthenticatedUser user = userAuthenticator.authenticatePassword(username, password);
        String clientId = (SaHolder.getRequest().getParam(OauthConstants.Param.CLIENT_ID) == null ? null : SaHolder.getRequest().getParam(OauthConstants.Param.CLIENT_ID).trim());
        boolean rememberMe = OauthTokenExtra.rememberMeParam(
                SaHolder.getRequest().getParam(OauthConstants.Param.REMEMBER_ME));
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.PASSWORD, rememberMe);
        return new PasswordAuthResult(user.userId());
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        AccessTokenModel accessTokenModel = super.getAccessToken(request, clientId, scopes);
        oauthSessionService.bindRefreshToken(accessTokenModel);
        return accessTokenModel;
    }
}
