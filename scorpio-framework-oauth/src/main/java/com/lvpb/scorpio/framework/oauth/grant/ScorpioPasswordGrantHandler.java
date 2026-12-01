package com.lvpb.scorpio.framework.oauth.grant;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.AuthUser;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.PasswordGrantTypeHandler;
import cn.dev33.satoken.oauth2.granttype.handler.model.PasswordAuthResult;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 密码 Grant 处理器（18 号规格 Q-O06——重写官方默认）
 *
 * <p><b>统一校验收敛</b>（2026-11-01 用户裁决：密码/验证码/扫码/社交在普通认证
 * 与 oauth 认证<b>同一套逻辑</b>）：登录校验经 {@link AuthFacade#authenticateOnly}
 * ——与 NATIVE 登录同一策略注册表（业务密码策略：散列校验 + 封禁 + 同码值
 * LOGIN_FAILED/LOGIN_LOCKED）+ 统一审计钩子；grant 语义为"凭据换 token 非会话登录"，
 * 故不走 login()（避免错误建立会话）——复合 id 构造与超时矩阵不在 grant 侧发生
 * （协议 token 体系 AccessTokenModel 独立于会话体系）。</p>
 *
 * <p><b>trusted 护栏</b>（17 号 Q-A12）：password grant 仅限可信第一方 client——
 * 非 trusted 恒拒（CLIENT_NOT_TRUSTED）；yml 路线（SPI 缺失）无 trusted 表达面，
 * fail-closed 恒拒。</p>
 *
 * @author lvpb
 */
public class ScorpioPasswordGrantHandler extends PasswordGrantTypeHandler {

    private final AuthFacade authFacade;

    /**
     * 客户端 SPI（trusted 护栏消费——ClientConfig.trusted 是 scorpio 自有语义，
     * 组件 SaClientModel 1.46 无对应字段，须直读 SPI；可空：yml 路线 fail-closed）
     */
    private final @Nullable AuthClientProvider clientProvider;

    /**
     * 构造注入。
     *
     * @param authFacade     登录门面（统一校验通道 authenticateOnly——与 NATIVE 同引擎）
     * @param clientProvider 客户端 SPI（可空——yml 路线时 password grant fail-closed）
     */
    public ScorpioPasswordGrantHandler(AuthFacade authFacade,
                                        @Nullable AuthClientProvider clientProvider) {
        this.authFacade = authFacade;
        this.clientProvider = clientProvider;
    }

    /**
     * trusted 护栏前置（18 号 v1.1 P0-3）：组件 PasswordGrantTypeHandler 无 trusted
     * 校验（字节码实证）——password grant 仅限可信 client（第一方自有应用，
     * 不向第三方开放账号密码代收）。校验失败抛 CLIENT_NOT_TRUSTED。
     *
     * <p><b>yml 路线 fail-closed</b>（v1.3 双路线兼容——边界审查裁决）：trusted 是
     * scorpio 自有语义（官方 SaClientModel 无对应字段）——AuthClientProvider 未实现
     * （纯 yml 路线）时无法声明 trusted，password grant 恒拒（高危授权 fail-closed，
     * 需要 password grant 必须走 SPI 路线）。</p>
     */
    @Override
    public AccessTokenModel getAccessToken(@NonNull SaRequest req, @NonNull String clientId,
                                            @NonNull List<String> scopes) {
        // provider null = yml 路线（无 trusted 表达面）→ 恒拒
        if (ObjectUtil.isNull(clientProvider)) {
            throw new FrameworkException(OAuthReason.CLIENT_NOT_TRUSTED);
        }
        ClientConfig clientConfig = clientProvider.findByClientId(clientId);
        if (ObjectUtil.isNull(clientConfig) || !clientConfig.trusted()) {
            throw new FrameworkException(OAuthReason.CLIENT_NOT_TRUSTED);
        }
        return super.getAccessToken(req, clientId, scopes);
    }

    @Override
    public PasswordAuthResult loginByUsernamePassword(@NonNull String username, @NonNull String password) {
        // 统一校验通道（2026-11-01 收敛）：与 NATIVE 登录同一策略（BCrypt+封禁+同码值）+ 审计钩子；
        // 审计载荷无 Web 上下文时降级 null（SaContextUtils 容错——单测/内联调用场景）
        String ip = SaContextUtils.safeIp();
        String userAgent = SaContextUtils.safeHeader("User-Agent");
        AuthUser user = authFacade.authenticateOnly(new LoginCommand(
                AuthConstants.GRANT_TYPE_PASSWORD, username, password, null, null, null, null,
                null, ClientType.ADMIN_WEB, ip, userAgent));
        // 复合 loginId（租户段取 TenantContext——与 AuthFacade.login 同语义链）
        String compositeId = CompositeLoginId.build(TenantContext.getTenantId(), user.userId());
        return new PasswordAuthResult(compositeId);
    }
}
