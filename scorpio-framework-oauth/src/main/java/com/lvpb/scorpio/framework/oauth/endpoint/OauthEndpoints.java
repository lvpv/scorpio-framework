package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.config.SaOAuth2ServerConfig;
import cn.dev33.satoken.oauth2.consts.SaOAuth2Consts;
import cn.dev33.satoken.oauth2.data.generate.SaOAuth2DataGenerate;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.CodeModel;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.error.SaOAuth2ErrorCode;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.processor.SaOAuth2ServerProcessor;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.oauth2.template.SaOAuth2Template;
import cn.dev33.satoken.oauth2.template.SaOAuth2Util;
import cn.dev33.satoken.util.SaResult;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.oauth.client.ClientAssertionAuthenticator;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthExceptionCode;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.pkce.OauthPkceService;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserInfoLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放协议 HTTP 入口（表单/URL；管理端登录也走 {@code /oauth2/token}）。
 *
 * @see <a href="https://sa-token.com/oauth2/oauth2-custom-api.html">oauth2-custom-api</a>
 * @see <a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>
 *
 * @author lvpb
 * @since 2026-12-09
 */
@RestController
public class OauthEndpoints {

    private final ObjectProvider<OauthUserInfoLoader> userInfoLoaders;
    private final ObjectProvider<OauthPkceService> pkceServices;
    private final ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators;

    /**
     * 创建实例。
     *
     * @param userInfoLoaders 用户信息加载器
     * @param pkceServices PKCE服务
     * @param assertionAuthenticators 断言认证器
     */
    public OauthEndpoints(
            ObjectProvider<OauthUserInfoLoader> userInfoLoaders,
            ObjectProvider<OauthPkceService> pkceServices,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        this.userInfoLoaders = userInfoLoaders;
        this.pkceServices = pkceServices;
        this.assertionAuthenticators = assertionAuthenticators;
    }

    /**
     * 处理授权请求。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.AUTHORIZE)
    public Object authorize() {
        return SaOAuth2ServerProcessor.instance.authorize();
    }

    /**
     * 按账号完成登录并建立会话。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.DO_LOGIN)
    public Object doLogin() {
        return SaOAuth2ServerProcessor.instance.doLogin();
    }

    /**
     * 处理用户确认授权。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.DO_CONFIRM)
    public Object doConfirm() {
        return SaOAuth2ServerProcessor.instance.doConfirm();
    }

    /**
     * 处理令牌请求。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.TOKEN)
    public Object token() {
        SaRequest req = SaHolder.getRequest();
        ClientAssertionAuthenticator assertion = assertionAuthenticators.getIfAvailable();
        if (Objects.nonNull(assertion)) {
            assertion.authenticateIfPresent(req);
        }
        String grantType = (Objects.isNull(req.getParam(OauthConstants.Param.GRANT_TYPE)) ? null : req.getParam(OauthConstants.Param.GRANT_TYPE).trim());
        if (OauthGrantTypes.AUTHORIZATION_CODE.equals(grantType)) {
            OauthPkceService pkce = pkceServices.getIfAvailable();
            if (Objects.nonNull(pkce)) {
                pkce.validateBeforeToken(req.getParam(OauthConstants.Param.CODE));
            }
        }
        return SaOAuth2ServerProcessor.instance.token();
    }

    /**
     * 按最新来源重新加载。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.REFRESH)
    public Object refresh() {
        return SaOAuth2ServerProcessor.instance.refresh();
    }

    /**
     * 作废令牌或授权。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.REVOKE)
    public Object revoke() {
        return SaOAuth2ServerProcessor.instance.revoke();
    }

    /**
     * 按客户端凭证签发令牌。
     *
     * @return 结果
     */
    @RequestMapping(OauthConstants.Path.CLIENT_TOKEN)
    public Object clientToken() {
        SaRequest req = SaHolder.getRequest();
        ClientAssertionAuthenticator assertion = assertionAuthenticators.getIfAvailable();
        if (Objects.nonNull(assertion)) {
            assertion.authenticateIfPresent(req);
        }
        return SaOAuth2ServerProcessor.instance.clientToken();
    }

    /**
     * RFC 7662 Token Introspection（access_token）。
     *
     * @return 键值结果
     */
    @PostMapping(OauthConstants.Path.INTROSPECT)
    public Map<String, Object> introspect() {
        String token = (Objects.isNull(SaHolder.getRequest().getParam(OauthConstants.Param.TOKEN)) ? null : SaHolder.getRequest().getParam(OauthConstants.Param.TOKEN).trim());
        if ((!StringUtils.hasText(token))) {
            token = (Objects.isNull(SaHolder.getRequest().getParam(OauthConstants.Param.ACCESS_TOKEN)) ? null : SaHolder.getRequest().getParam(OauthConstants.Param.ACCESS_TOKEN).trim());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if ((!StringUtils.hasText(token))) {
            body.put("active", false);
            return body;
        }
        AccessTokenModel model = SaOAuth2Util.getAccessToken(token);
        if (Objects.isNull(model) || model.getExpiresIn() <= 0) {
            body.put("active", false);
            return body;
        }
        body.put("active", true);
        body.put("client_id", model.clientId);
        body.put("token_type", (!StringUtils.hasText(model.tokenType) ? OauthConstants.BEARER : model.tokenType));
        body.put("exp", model.expiresTime);
        body.put("iat", model.createTime > 0 ? model.createTime / 1000 : null);
        body.put("sub", Objects.isNull(model.loginId) ? null : String.valueOf(model.loginId));
        if (Objects.nonNull(model.scopes) && !model.scopes.isEmpty()) {
            body.put("scope", String.join(" ", model.scopes));
        }
        if ((StringUtils.hasText(model.grantType))) {
            body.put("grant_type", model.grantType);
        }
        return body;
    }

    /**
     * 前后端分离授权探测：给<strong>本站授权页</strong>用，返回 {@link ActionResult}。
     *
     * <ul>
     *   <li>{@link OauthExceptionCode#AUTHORIZE_NEED_LOGIN} → 跳统一登录</li>
     *   <li>{@link OauthExceptionCode#AUTHORIZE_NEED_CONFIRM} → 展示确认授权</li>
     *   <li>成功 → {@link OauthRedirectUriResult}</li>
     * </ul>
     *
     * @return 结果
     */
    @PostMapping(OauthConstants.Path.GET_REDIRECT_URI)
    public ActionResult<OauthRedirectUriResult> getRedirectUri() {
        SaRequest req = SaHolder.getRequest();
        SaOAuth2ServerConfig cfg = SaOAuth2Manager.getServerConfig();
        SaOAuth2DataGenerate dataGenerate = SaOAuth2Manager.getDataGenerate();
        SaOAuth2Template oauth2Template = SaOAuth2Manager.getTemplate();
        String responseType = req.getParamNotNull(SaOAuth2Consts.Param.response_type);

        SaOAuth2ServerProcessor.instance.checkAuthorizeResponseType(responseType, req, cfg);

        long loginId = SaOAuth2Manager.getStpLogic().getLoginId(0L);
        if (loginId == 0L) {
            return ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_LOGIN);
        }

        RequestAuthModel ra = SaOAuth2Manager.getDataResolver().readRequestAuthModel(req, loginId);
        SaOAuth2Strategy.instance.userAuthorizeClientCheck.run(ra.loginId, ra.clientId);
        oauth2Template.checkRedirectUri(ra.clientId, ra.redirectUri);
        oauth2Template.checkContractScope(ra.clientId, ra.scopes);

        boolean needConfirm = oauth2Template.isNeedCarefulConfirm(ra.loginId, ra.clientId, ra.scopes);
        if (needConfirm) {
            SaClientModel client = oauth2Template.checkClientModel(ra.clientId);
            if (!Boolean.TRUE.equals(client.getIsAutoConfirm())) {
                return ActionResult.error(OauthExceptionCode.AUTHORIZE_NEED_CONFIRM);
            }
        }

        if (SaOAuth2Consts.ResponseType.code.equals(ra.responseType)) {
            CodeModel codeModel = dataGenerate.generateCode(ra);
            String redirectUri = dataGenerate.buildRedirectUri(ra.redirectUri, codeModel.code, ra.state);
            return ActionResult.success(new OauthRedirectUriResult(redirectUri));
        }
        if (SaOAuth2Consts.ResponseType.token.equals(ra.responseType)) {
            AccessTokenModel at = dataGenerate.generateAccessToken(ra, false, null);
            String redirectUri = dataGenerate.buildImplicitRedirectUri(
                    ra.redirectUri, at.accessToken, ra.state);
            return ActionResult.success(new OauthRedirectUriResult(redirectUri));
        }
        throw new SaOAuth2Exception("无效 response_type: " + ra.responseType)
                .setCode(SaOAuth2ErrorCode.CODE_30125);
    }

    /** 资源：需要 OAuth access_token。管理台资料请用 /auth/profile。 */
    @RequestMapping(OauthConstants.Path.USERINFO)
    public Object userinfo() {
        AccessTokenModel token = SaOAuth2Util.currentAccessToken();
        Long userId = LoginIds.parseUserId(token.loginId);
        if (Objects.isNull(userId) || userId <= 0L) {
            return SaResult.error(OauthConstants.View.NO_USER);
        }
        List<String> scopes = Objects.isNull(token.scopes) ? List.of() : List.copyOf(token.scopes);
        SaResult result = SaResult.ok();
        OauthUserInfoLoader loader = userInfoLoaders.getIfAvailable();
        if (Objects.nonNull(loader)) {
            Map<String, Object> claims = loader.load(userId, scopes);
            if (Objects.nonNull(claims)) {
                claims.forEach((key, value) -> {
                    if ((StringUtils.hasText(key)) && Objects.nonNull(value)) {
                        result.set(key, value);
                    }
                });
            }
        }
        result.set(OauthConstants.Claim.LOGIN_ID, userId);
        result.set("sub", String.valueOf(userId));
        result.set(OauthConstants.Param.CLIENT_ID, token.clientId);
        result.set(OauthConstants.Param.SCOPE, String.join(" ", scopes));
        return result;
    }
}
