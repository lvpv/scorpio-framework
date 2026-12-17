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
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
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

    /**
     * 创建实例。
     *
     * @param deviceAuthorizationService 设备授权服务
     * @param assertionAuthenticators 断言认证器
     */
    public DeviceAuthorizationEndpoint(
            DeviceAuthorizationService deviceAuthorizationService,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        this.deviceAuthorizationService = deviceAuthorizationService;
        this.assertionAuthenticators = assertionAuthenticators;
    }

    /**
     * 发起设备码授权。
     *
     * @return 键值结果
     */
    @PostMapping(OauthConstants.Path.DEVICE_AUTHORIZATION)
    public Map<String, Object> deviceAuthorization() {
        if (!deviceAuthorizationService.enabled()) {
            throw new SaOAuth2Exception("未开放 device 授权");
        }
        SaRequest req = SaHolder.getRequest();
        ClientAssertionAuthenticator assertion = assertionAuthenticators.getIfAvailable();
        if (Objects.nonNull(assertion)) {
            assertion.authenticateIfPresent(req);
        }
        ClientIdAndSecretModel idSecret = SaOAuth2Manager.getDataResolver().readClientIdAndSecret(req);
        SaClientModel client = SaOAuth2Manager.getTemplate()
                .checkClientSecret(idSecret.getClientId(), idSecret.getClientSecret());
        if (!client.getAllowGrantTypes().contains(OauthGrantTypes.DEVICE_CODE)) {
            throw new SaOAuth2Exception("应用未开放的 grant_type: " + OauthGrantTypes.DEVICE_CODE);
        }
        List<String> scopes = parseScopes(req.getParam(OauthConstants.Param.SCOPE));
        if (!scopes.isEmpty()) {
            SaOAuth2Manager.getTemplate().checkContractScope(client.getClientId(), scopes);
        }
        return deviceAuthorizationService.issue(client.getClientId(), scopes);
    }

    /**
     * 确认页探测：返回待确认说明（前端可渲染）。
     *
     * @return 键值结果
     */
    @GetMapping(OauthConstants.Path.DEVICE)
    public Map<String, Object> devicePage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "请在已登录状态下 POST /oauth2/device/confirm，提交 user_code 与 approve");
        String userCode = (Objects.isNull(SaHolder.getRequest().getParam(OauthConstants.Param.USER_CODE)) ? null : SaHolder.getRequest().getParam(OauthConstants.Param.USER_CODE).trim());
        if ((StringUtils.hasText(userCode))) {
            body.put("user_code", userCode);
        }
        return body;
    }

    /**
     * 确认用户已授权该设备。
     *
     * @return 结果
     */
    @PostMapping(OauthConstants.Path.DEVICE_CONFIRM)
    public ActionResult<Void> confirm() {
        if (!deviceAuthorizationService.enabled()) {
            throw new SaOAuth2Exception("未开放 device 授权");
        }
        Object loginId = StpUtil.getLoginIdDefaultNull();
        if (Objects.isNull(loginId)) {
            throw new SaOAuth2Exception("请先登录后再确认设备授权");
        }
        SaRequest req = SaHolder.getRequest();
        String userCode = req.getParamNotNull(OauthConstants.Param.USER_CODE);
        boolean approve = parseApprove(req.getParam(OauthConstants.Param.APPROVE));
        deviceAuthorizationService.decide(userCode, loginId, approve);
        return ActionResult.success();
    }

    private static List<String> parseScopes(@Nullable String scope) {
        if ((!StringUtils.hasText(scope))) {
            return List.of();
        }
        return Arrays.stream(scope.trim().split("[\\s,]+"))
                .map(String::trim)
                .filter(s -> StringUtils.hasText(s))
                .toList();
    }

    private static boolean parseApprove(@Nullable String raw) {
        if ((!StringUtils.hasText(raw))) {
            return true;
        }
        String value = raw.trim().toLowerCase();
        return !"false".equals(value) && !"0".equals(value) && !"deny".equals(value);
    }
}
