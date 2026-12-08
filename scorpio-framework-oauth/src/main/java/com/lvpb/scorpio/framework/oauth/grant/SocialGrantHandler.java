package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;

/**
 * 自定义 grant_type={@code social}：平台 + 社交用户 id → 互通 AT/RT。
 */
@RequiredArgsConstructor
public class SocialGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull GrantLoginSupport grantLoginSupport;

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.SOCIAL;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String platform = request.getParamNotNull(OauthConstants.Param.PLATFORM);
        String socialUserId = request.getParamNotNull(OauthConstants.Param.SOCIAL_USER_ID);
        OauthAuthenticatedUser user = userAuthenticator.authenticateSocial(platform, socialUserId);
        boolean rememberMe = GrantLoginSupport.readRememberMe(request.getParam(OauthConstants.Param.REMEMBER_ME));
        grantLoginSupport.establishSession(clientId, user, OauthGrantTypes.SOCIAL, rememberMe);
        return grantLoginSupport.issueAccessToken(clientId, user.userId(), scopes, OauthGrantTypes.SOCIAL);
    }
}
