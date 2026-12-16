package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.data.model.request.ClientIdAndSecretModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.oauth.client.ClientAssertionAuthenticator;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.device.DeviceAuthorizationService;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RFC 8628 Device Authorization 端点 + 用户确认。
 *
 * @author lvpb
 * @since 2026-12-10
 */
@RestController
public class DeviceAuthorizationEndpoint {

    private final DeviceAuthorizationService deviceAuthorizationService;
    private final ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators;

    public DeviceAuthorizationEndpoint(
            DeviceAuthorizationService deviceAuthorizationService,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        this.deviceAuthorizationService = deviceAuthorizationService;
        this.assertionAuthenticators = assertionAuthenticators;
    }

    @PostMapping(OauthConstants.Path.DEVICE_AUTHORIZATION)
    public Map<String, Object> deviceAuthorization() {
        if (!deviceAuthorizationService.enabled()) {
            throw new SaOAuth2Exception("未开放 device 授权");
        }
        SaRequest req = SaHolder.getRequest();
        ClientAssertionAuthenticator assertion = assertionAuthenticators.getIfAvailable();
        if (assertion != null) {
            assertion.authenticateIfPresent(req);
        }
        ClientIdAndSecretModel idSecret = SaOAuth2Manager.getDataResolver().readClientIdAndSecret(req);
        SaClientModel client = SaOAuth2Manager.getTemplate()
                .checkClientSecret(idSecret.getClientId(), idSecret.getClientSecret());
        if (!client.getAllowGrantTypes().contains(OauthGrantTypes.DEVICE_CODE)
                && !client.getAllowGrantTypes().contains(OauthGrantTypes.DEVICE_CODE_SHORT)) {
            throw new SaOAuth2Exception("应用未开放的 grant_type: device_code");
        }
        List<String> scopes = parseScopes(req.getParam(OauthConstants.Param.SCOPE));
        if (!scopes.isEmpty()) {
            SaOAuth2Manager.getTemplate().checkContractScope(client.getClientId(), scopes);
        }
        return deviceAuthorizationService.issue(client.getClientId(), scopes);
    }

    /**
     * 确认页探测：返回待确认说明（前端可渲染）。
     */
    @GetMapping(OauthConstants.Path.DEVICE)
    public Map<String, Object> devicePage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "请在已登录状态下 POST /oauth2/device/confirm，提交 user_code 与 approve");
        String userCode = (SaHolder.getRequest().getParam(OauthConstants.Param.USER_CODE) == null ? null : SaHolder.getRequest().getParam(OauthConstants.Param.USER_CODE).trim());
        if ((userCode != null && !userCode.isBlank())) {
            body.put("user_code", userCode);
        }
        return body;
    }

    @PostMapping(OauthConstants.Path.DEVICE_CONFIRM)
    public ActionResult<Void> confirm() {
        if (!deviceAuthorizationService.enabled()) {
            throw new SaOAuth2Exception("未开放 device 授权");
        }
        Object loginId = StpUtil.getLoginIdDefaultNull();
        if (loginId == null) {
            throw new SaOAuth2Exception("请先登录后再确认设备授权");
        }
        SaRequest req = SaHolder.getRequest();
        String userCode = req.getParamNotNull(OauthConstants.Param.USER_CODE);
        boolean approve = parseApprove(req.getParam(OauthConstants.Param.APPROVE));
        deviceAuthorizationService.decide(userCode, loginId, approve);
        return ActionResult.success();
    }

    private static List<String> parseScopes(@Nullable String scope) {
        if ((scope == null || scope.isBlank())) {
            return List.of();
        }
        return Arrays.stream(scope.trim().split("[\\s,]+"))
                .map(String::trim)
                .filter(s -> s != null && !s.isBlank())
                .toList();
    }

    private static boolean parseApprove(@Nullable String raw) {
        if ((raw == null || raw.isBlank())) {
            return true;
        }
        String value = raw.trim().toLowerCase();
        return !"false".equals(value) && !"0".equals(value) && !"deny".equals(value);
    }
}
