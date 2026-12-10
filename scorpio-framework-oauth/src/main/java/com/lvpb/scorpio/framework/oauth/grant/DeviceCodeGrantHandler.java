package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.device.DeviceAuthorizationService;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * Device Code 换票：{@code grant_type=urn:ietf:params:oauth:grant-type:device_code}（兼容 {@code device_code}）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DeviceCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull DeviceAuthorizationService deviceAuthorizationService;
    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;

    public DeviceCodeGrantHandler(
            @NonNull DeviceAuthorizationService deviceAuthorizationService,
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService) {
        this.deviceAuthorizationService = deviceAuthorizationService;
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
    }

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.DEVICE_CODE;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        String deviceCode = StrUtil.trim(request.getParamNotNull(OauthConstants.Param.DEVICE_CODE));
        JSONObject approved = deviceAuthorizationService.poll(deviceCode, clientId);
        Long userId = LoginIds.parseUserId(approved.getStr("loginId"));
        if (userId == null || userId <= 0L) {
            throw new SaOAuth2Exception("device 授权缺少有效 loginId");
        }
        OauthAuthenticatedUser user = userAuthenticator.loadActiveUser(userId);
        List<String> effectiveScopes = readScopes(approved);
        if (effectiveScopes.isEmpty() && scopes != null) {
            effectiveScopes = scopes;
        }
        oauthSessionService.establishSession(clientId, user, OauthGrantTypes.DEVICE_CODE, false);

        RequestAuthModel ra = new RequestAuthModel();
        ra.clientId = clientId;
        ra.loginId = user.userId();
        ra.scopes = effectiveScopes;
        AccessTokenModel at = SaOAuth2Manager.getDataGenerate()
                .generateAccessToken(ra, true, atm -> atm.grantType = OauthGrantTypes.DEVICE_CODE);
        oauthSessionService.bindRefreshToken(at);
        return at;
    }

    private static List<String> readScopes(JSONObject approved) {
        Object raw = approved.get("scopes");
        if (raw instanceof JSONArray array) {
            List<String> list = new ArrayList<>(array.size());
            for (Object item : array) {
                if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                    list.add(String.valueOf(item));
                }
            }
            return list;
        }
        return List.of();
    }
}
