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
 * 自定义 grant_type={@code qr_code}：扫码票据 → 互通 AT/RT。
 *
 * @author lvpb
 * @since 2026-12-07
 */
@RequiredArgsConstructor
public class QrCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.QR_CODE;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String qrCodeId = request.getParamNotNull(OauthConstants.Param.QR_CODE_ID);
        OauthAuthenticatedUser user = userAuthenticator.authenticateQr(qrCodeId);
        boolean rememberMe = OauthTokenExtra.rememberMeParam(
                request.getParam(OauthConstants.Param.REMEMBER_ME));
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.QR_CODE, rememberMe);
        return oauthSessionService.issueAccessToken(
                clientId, user.userId(), scopes, OauthGrantTypes.QR_CODE);
    }
}
