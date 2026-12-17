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
import java.util.Objects;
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

    /**
     * 创建实例。
     *
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     */
    public PasswordGrantHandler(
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService) {
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param username 用户名
     * @param password 密码
     * @return 结果
     */
    @Override
    public PasswordAuthResult loginByUsernamePassword(String username, String password) {
        OauthAuthenticatedUser user = userAuthenticator.authenticatePassword(username, password);
        String clientId = (Objects.isNull(SaHolder.getRequest().getParam(OauthConstants.Param.CLIENT_ID)) ? null : SaHolder.getRequest().getParam(OauthConstants.Param.CLIENT_ID).trim());
        boolean rememberMe = OauthTokenExtra.rememberMeParam(
                SaHolder.getRequest().getParam(OauthConstants.Param.REMEMBER_ME));
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.PASSWORD, rememberMe);
        return new PasswordAuthResult(user.userId());
    }

    /**
     * 用授权码或刷新流程换访问令牌。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @param clientId 客户端标识
     * @param scopes 范围
     * @return 结果
     */
    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        AccessTokenModel accessTokenModel = super.getAccessToken(request, clientId, scopes);
        oauthSessionService.bindRefreshToken(accessTokenModel);
        return accessTokenModel;
    }
}
