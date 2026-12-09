package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.session.OauthTokenExtra;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import com.lvpb.scorpio.framework.social.model.SocialBoundUser;
import com.lvpb.scorpio.framework.social.service.SocialLoginService;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 自定义 grant_type={@code social}：platform + social_user_id → 互通 AT/RT。
 *
 * <p>若装配了 {@link SocialLoginService}：{@code requireBound} 解析绑定，再
 * {@link OauthUserAuthenticator#loadActiveUser} 校验用户可登录；否则回落
 * {@link OauthUserAuthenticator#authenticateSocial}。</p>
 *
 * @author lvpb
 * @since 2026-12-07
 */
public class SocialGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;
    private final @NonNull ObjectProvider<SocialLoginService> socialLoginService;

    /**
     * @param userAuthenticator   业务验身
     * @param oauthSessionService 会话与发票
     * @param socialLoginService  社交编排（可空）
     */
    public SocialGrantHandler(
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService,
            @NonNull ObjectProvider<SocialLoginService> socialLoginService) {
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
        this.socialLoginService = socialLoginService;
    }

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.SOCIAL;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String platform = request.getParamNotNull(OauthConstants.Param.PLATFORM);
        String socialUserId = request.getParamNotNull(OauthConstants.Param.SOCIAL_USER_ID);
        OauthAuthenticatedUser user = resolveUser(platform, socialUserId);
        boolean rememberMe = OauthTokenExtra.rememberMeParam(
                request.getParam(OauthConstants.Param.REMEMBER_ME));
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.SOCIAL, rememberMe);
        return oauthSessionService.issueAccessToken(
                clientId, user.userId(), scopes, OauthGrantTypes.SOCIAL);
    }

    private @NonNull OauthAuthenticatedUser resolveUser(
            @NonNull String platform, @NonNull String socialUserId) {
        SocialLoginService social = socialLoginService.getIfAvailable();
        if (ObjectUtil.isNotNull(social)) {
            SocialBoundUser bound = social.requireBound(platform, socialUserId);
            return userAuthenticator.loadActiveUser(bound.userId());
        }
        return userAuthenticator.authenticateSocial(platform, socialUserId);
    }
}
