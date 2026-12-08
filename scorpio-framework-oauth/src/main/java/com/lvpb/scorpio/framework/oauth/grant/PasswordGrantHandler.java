package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.oauth2.granttype.handler.PasswordGrantTypeHandler;
import cn.dev33.satoken.oauth2.granttype.handler.model.PasswordAuthResult;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import org.jspecify.annotations.NonNull;

/**
 * 官方 password：验身 + 建会话；AT/RT 由父类 {@code getAccessToken} 签发（互通）。
 */
public class PasswordGrantHandler extends PasswordGrantTypeHandler {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull GrantLoginSupport grantLoginSupport;

    public PasswordGrantHandler(
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull GrantLoginSupport grantLoginSupport) {
        this.userAuthenticator = userAuthenticator;
        this.grantLoginSupport = grantLoginSupport;
    }

    @Override
    public PasswordAuthResult loginByUsernamePassword(String username, String password) {
        OauthAuthenticatedUser user = userAuthenticator.authenticatePassword(username, password);
        String clientId = StrUtil.trim(SaHolder.getRequest().getParam(OauthConstants.Param.CLIENT_ID));
        boolean rememberMe = GrantLoginSupport.readRememberMe(
                SaHolder.getRequest().getParam(OauthConstants.Param.REMEMBER_ME));
        grantLoginSupport.establishSession(clientId, user, OauthGrantTypes.PASSWORD, rememberMe);
        return new PasswordAuthResult(user.userId());
    }
}
