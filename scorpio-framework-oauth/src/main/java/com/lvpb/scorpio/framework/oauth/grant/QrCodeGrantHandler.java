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
 * 扫码登录 Grant 处理器（grant_type=qr_code——2026-11-01 用户新增）。
 *
 * <p><b>架构价值实证</b>：auth 侧业务注册扫码策略（LoginStrategy SPI）进策略表后，
 * 本 Handler 仅按统一收敛通道（{@link AuthFacade#authenticateOnly}）转发——
 * 与 NATIVE 扫码登录<b>同一策略同一次性消费同一码值</b>；扫码流程三接口
 * （生成/扫码确认/轮询）归业务端点（零端点纪律），本 Handler 只承担
 * "Web 端轮询发现已确认后换取 access_token"的协议换发。</p>
 *
 * <p>请求参数：qrCodeId（业务扫码状态机生成的票据——CONFIRMED 态才有效）。</p>
 *
 * @author lvpb
 */
public class QrCodeGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final AuthFacade authFacade;

    /**
     * 构造注入。
     *
     * @param authFacade 登录门面（统一校验通道——票据消费在策略层）
     */
    public QrCodeGrantHandler(AuthFacade authFacade) {
        this.authFacade = authFacade;
    }

    /**
     * 自定义 grant_type 标识。
     *
     * @return "qr_code"
     */
    @Override
    public String getHandlerGrantType() {
        return AuthConstants.GRANT_TYPE_QR_CODE;
    }

    /**
     * CONFIRMED 票据 → AccessToken。
     *
     * @param req      请求参数（qrCodeId）
     * @param clientId 客户端 ID
     * @param scopes   授权范围
     * @return AccessToken
     */
    @Override
    public AccessTokenModel getAccessToken(@NonNull SaRequest req, @NonNull String clientId,
                                             @NonNull List<String> scopes) {
        String qrCodeId = req.getParamNotNull("qrCodeId");
        // 统一校验通道（票据一次性消费在业务的扫码策略经其凭据存储）
        String ip = SaContextUtils.safeIp();
        AuthUser user = authFacade.authenticateOnly(new LoginCommand(
                AuthConstants.GRANT_TYPE_QR_CODE, null, null, null, null, null, null,
                null, ClientType.ADMIN_WEB, ip, null, qrCodeId));

        // 复合 loginId（租户段取 TenantContext——与 AuthFacade.login 同语义链）
        String compositeId = CompositeLoginId.build(TenantContext.getTenantId(), user.userId());
        RequestAuthModel ra = new RequestAuthModel();
        ra.clientId = clientId;
        ra.loginId = compositeId;
        ra.scopes = scopes;
        return SaOAuth2Manager.getDataGenerate().generateAccessToken(ra, true,
                atm -> atm.grantType = AuthConstants.GRANT_TYPE_QR_CODE);
    }
}
