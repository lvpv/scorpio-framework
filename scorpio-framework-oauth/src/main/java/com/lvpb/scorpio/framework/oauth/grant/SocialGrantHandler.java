package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 社交登录 Grant 处理器（18 号规格 Q-O06——自定义 grant_type=social）
 *
 * <p><b>统一校验收敛</b>（2026-11-01 用户裁决：与 NATIVE 同一套逻辑）：
 * 平台绑定查询经 {@link AuthFacade#authenticateOnly}——业务社交策略
 * 同链（findUserBySocial + 同码值 SOCIAL_NOT_BOUND）+ 统一审计钩子。</p>
 *
 * <p>请求参数约定：platform（平台标识）+ socialUserId（平台用户唯一标识
 * 即 openId）——业务在回调端点先经 SocialLoginTemplate 完成三方换取后
 * 持有此两值再调 grant。</p>
 *
 * @author lvpb
 */
public class SocialGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final AuthFacade authFacade;

    /**
     * 客户端 SPI（allowPlatforms 平台白名单消费——可空：yml 路线跳过校验不限）
     */
    private final @Nullable AuthClientProvider clientProvider;

    /**
     * 构造注入。
     *
     * @param authFacade     登录门面（统一校验通道 authenticateOnly——与 NATIVE 同引擎）
     * @param clientProvider 客户端 SPI（可空——yml 路线时平台白名单退化不限）
     */
    public SocialGrantHandler(AuthFacade authFacade, @Nullable AuthClientProvider clientProvider) {
        this.authFacade = authFacade;
        this.clientProvider = clientProvider;
    }

    /**
     * 自定义 grant_type 标识。
     *
     * @return "social"
     */
    @Override
    public String getHandlerGrantType() {
        return AuthConstants.GRANT_TYPE_SOCIAL;
    }

    /**
     * 社交绑定校验 → AccessToken。
     *
     * @param req      请求参数（platform + socialUserId）
     * @param clientId 客户端 ID
     * @param scopes   授权范围
     * @return AccessToken
     */
    @Override
    public AccessTokenModel getAccessToken(@NonNull SaRequest req, @NonNull String clientId,
                                             @NonNull List<String> scopes) {
        String platform = req.getParamNotNull("platform");
        String socialUserId = req.getParamNotNull("socialUserId");

        // 平台白名单（ClientConfig.allowPlatforms 消费点——18 号 v1.1 接线：
        // 空 = 不限；非空 = platform 必须 ∈ 白名单；v1.3 yml 路线 provider null 跳过校验（不限））
        if (ObjectUtil.isNotNull(clientProvider)) {
            ClientConfig clientConfig = clientProvider.findByClientId(clientId);
            if (ObjectUtil.isNotNull(clientConfig) && ObjectUtil.isNotNull(clientConfig.allowPlatforms())
                    && !clientConfig.allowPlatforms().isEmpty()
                    && !clientConfig.allowPlatforms().contains(platform)) {
                throw new FrameworkException(OAuthReason.PLATFORM_NOT_ALLOWED);
            }
        }

        // 统一校验通道（与 NATIVE 社交登录同一策略——绑定查询+同码值 SOCIAL_NOT_BOUND+审计钩子）
        String ip = SaContextUtils.safeIp();
        AuthUser user = authFacade.authenticateOnly(new LoginCommand(
                AuthConstants.GRANT_TYPE_SOCIAL, null, null, null, null,
                platform, socialUserId, null, ClientType.ADMIN_WEB, ip, null));

        // 复合 loginId（租户段取 TenantContext——与 AuthFacade.login 同语义链）
        String compositeId = CompositeLoginId.build(TenantContext.getTenantId(), user.userId());
        RequestAuthModel ra = new RequestAuthModel();
        ra.clientId = clientId;
        ra.loginId = compositeId;
        ra.scopes = scopes;
        return SaOAuth2Manager.getDataGenerate().generateAccessToken(ra, true,
                atm -> atm.grantType = AuthConstants.GRANT_TYPE_SOCIAL);
    }
}
