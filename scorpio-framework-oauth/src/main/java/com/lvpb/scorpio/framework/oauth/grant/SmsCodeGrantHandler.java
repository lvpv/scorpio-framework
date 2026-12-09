package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.session.OauthTokenExtra;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;

/**
 * 自定义 grant_type={@code sms_code}：手机号 + 验证码 → 互通 AT/RT。
 *
 * @author lvpb
 * @since 2026-12-07
 * @see <a href="https://sa-token.com/oauth2/oauth2-custom-grant_type.html">oauth2-custom-grant_type</a>
 */
@RequiredArgsConstructor
public class SmsCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.SMS_CODE;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String phone = request.getParamNotNull(OauthConstants.Param.PHONE);
        String code = request.getParamNotNull(OauthConstants.Param.CODE);
        OauthAuthenticatedUser user = userAuthenticator.authenticateSms(phone, code);
        boolean rememberMe = OauthTokenExtra.rememberMeParam(
                request.getParam(OauthConstants.Param.REMEMBER_ME));
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.SMS_CODE, rememberMe);
        return oauthSessionService.issueAccessToken(
                clientId, user.userId(), scopes, OauthGrantTypes.SMS_CODE);
    }
}
