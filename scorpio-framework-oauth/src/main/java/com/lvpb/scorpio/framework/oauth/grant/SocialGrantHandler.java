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
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationContext;

/**
 * grant_type=social。有 social 模块时反射 requireBound；否则走 authenticator。
 */
public class SocialGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private static final String SOCIAL_LOGIN_SERVICE =
            "com.lvpb.scorpio.framework.social.service.SocialLoginService";

    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;
    private final @NonNull ApplicationContext applicationContext;

    public SocialGrantHandler(
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService,
            @NonNull ApplicationContext applicationContext) {
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
        this.applicationContext = applicationContext;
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
        Long boundUserId = requireBoundUserId(platform, socialUserId);
        if (boundUserId != null) {
            return userAuthenticator.loadActiveUser(boundUserId);
        }
        return userAuthenticator.authenticateSocial(platform, socialUserId);
    }

    private Long requireBoundUserId(String platform, String socialUserId) {
        try {
            Class<?> type = Class.forName(SOCIAL_LOGIN_SERVICE);
            Object social = applicationContext.getBeanProvider(type).getIfAvailable();
            if (social == null) {
                return null;
            }
            Object bound = type.getMethod("requireBound", String.class, String.class)
                    .invoke(social, platform, socialUserId);
            Object userId = bound.getClass().getMethod("userId").invoke(bound);
            return userId instanceof Long id ? id : null;
        } catch (ClassNotFoundException ex) {
            return null;
        } catch (java.lang.reflect.InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
