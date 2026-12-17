package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.device.DeviceAuthorizationService;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;

/**
 * Device Code 换票：{@code grant_type=urn:ietf:params:oauth:grant-type:device_code}。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DeviceCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull DeviceAuthorizationService deviceAuthorizationService;
    private final @NonNull OauthUserAuthenticator userAuthenticator;
    private final @NonNull OauthSessionService oauthSessionService;

    /**
     * 创建实例。
     *
     * @param deviceAuthorizationService 设备授权服务
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     */
    public DeviceCodeGrantHandler(
            @NonNull DeviceAuthorizationService deviceAuthorizationService,
            @NonNull OauthUserAuthenticator userAuthenticator,
            @NonNull OauthSessionService oauthSessionService) {
        this.deviceAuthorizationService = deviceAuthorizationService;
        this.userAuthenticator = userAuthenticator;
        this.oauthSessionService = oauthSessionService;
    }

    /**
     * 返回本处理器负责的 grant_type。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.DEVICE_CODE;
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
        String deviceCode = trim(request.getParamNotNull(OauthConstants.Param.DEVICE_CODE));
        Map<String, Object> approved = deviceAuthorizationService.poll(deviceCode, clientId);
        Object loginIdRaw = approved.get("loginId");
        Long userId = LoginIds.parseUserId(Objects.isNull(loginIdRaw) ? null : String.valueOf(loginIdRaw));
        if (Objects.isNull(userId) || userId <= 0L) {
            throw new SaOAuth2Exception("device 授权缺少有效 loginId");
        }
        OauthAuthenticatedUser user = userAuthenticator.loadActiveUser(userId);
        List<String> effectiveScopes = readScopes(approved);
        if (effectiveScopes.isEmpty() && Objects.nonNull(scopes)) {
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

    private static List<String> readScopes(Map<String, Object> approved) {
        Object raw = approved.get("scopes");
        if (raw instanceof Collection<?> collection) {
            List<String> list = new ArrayList<>(collection.size());
            for (Object item : collection) {
                if (Objects.nonNull(item)) {
                    String text = String.valueOf(item);
                    if (!text.isBlank()) {
                        list.add(text);
                    }
                }
            }
            return list;
        }
        return List.of();
    }

    private static String trim(String value) {
        return Objects.isNull(value) ? null : value.trim();
    }
}
