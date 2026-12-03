package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * 短信验证码 Grant 处理器（18 号规格 Q-O06——自定义 grant_type=sms_code）
 *
 * <p><b>统一校验收敛</b>（2026-11-01 用户裁决：与 NATIVE 同一套逻辑）：
 * 验证码校验 + 手机号查用户经 {@link AuthFacade#authenticateOnly}——
 * 业务短信策略同链（其凭据组件一次性校验 + findByPhone + 同码值
 * SMS_CODE_INVALID/LOGIN_FAILED）+ 统一审计钩子。</p>
 *
 * @author lvpb
 */
public class SmsCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final AuthFacade authFacade;

    /**
     * 构造注入。
     *
     * @param authFacade 登录门面（统一校验通道——业务凭据组件复用经策略层）
     */
    public SmsCodeGrantHandler(AuthFacade authFacade) {
        this.authFacade = authFacade;
    }

    /**
     * 自定义 grant_type 标识。
     *
     * @return "sms_code"
     */
    @Override
    public String getHandlerGrantType() {
        return AuthConstants.GRANT_TYPE_SMS_CODE;
    }

    /**
     * 短信验证码校验 → AccessToken。
     *
     * @param req      请求参数（phone + code）
     * @param clientId 客户端 ID
     * @param scopes   授权范围
     * @return AccessToken
     */
    @Override
    public AccessTokenModel getAccessToken(@NonNull SaRequest req, @NonNull String clientId,
                                             @NonNull List<String> scopes) {
        String phone = req.getParamNotNull("phone");
        String code = req.getParamNotNull("code");
        // 统一校验通道（与 NATIVE 短信登录同一策略——验证码一次性校验+用户查询+同码值）
        String ip = SaContextUtils.safeIp();
        AuthUser user = authFacade.authenticateOnly(new LoginCommand(
                AuthConstants.GRANT_TYPE_SMS_CODE, null, null, phone, code, null, null,
                null, ClientType.ADMIN_WEB, ip, null));

        // 复合 loginId（租户段取 TenantContext——与 AuthFacade.login 同语义链）
        String compositeId = CompositeLoginId.build(TenantContext.getTenantId(), user.userId());
        RequestAuthModel ra = new RequestAuthModel();
        ra.clientId = clientId;
        ra.loginId = compositeId;
        ra.scopes = scopes;
        return SaOAuth2Manager.getDataGenerate().generateAccessToken(ra, true,
                atm -> atm.grantType = AuthConstants.GRANT_TYPE_SMS_CODE);
    }
}
