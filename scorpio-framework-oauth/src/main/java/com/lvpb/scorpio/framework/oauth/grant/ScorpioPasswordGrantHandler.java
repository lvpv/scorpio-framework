package com.lvpb.scorpio.framework.oauth.grant;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.granttype.handler.PasswordGrantTypeHandler;
import cn.dev33.satoken.oauth2.granttype.handler.model.PasswordAuthResult;
import cn.dev33.satoken.stp.StpUtil;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 密码 Grant 处理器（18 号规格 Q-O06——重写官方默认）
 *
 * <p><b>统一校验 + 会话互通</b>：password grant 经 {@link AuthFacade#login} 建会话
 * （与 NATIVE 同一策略/审计/互斥），再由 {@code SaOAuth2Strategy.createAccessToken}
 * 返回同一枚会话令牌（官方「OAuth2 与登录会话数据互通」）。</p>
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
     * @param authFacade     登录门面（password grant 建会话——与 NATIVE 同引擎）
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
     *
     * @param req      请求
     * @param clientId 客户端标识
     * @param scopes   授权范围
     * @return AccessToken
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

    /**
     * 账号密码 → 建会话（官方 password 默认走 doLoginHandle；此处收敛到 AuthFacade，
     * 并带上客户端同端互斥 / access 超时）。后续 generateAccessToken 经
     * createAccessToken 互通策略取同一枚会话令牌。
     *
     * @param username 用户名
     * @param password 密码
     * @return 含 loginId 的认证结果
     */
    @Override
    public PasswordAuthResult loginByUsernamePassword(@NonNull String username, @NonNull String password) {
        String ip = SaContextUtils.safeIp();
        String userAgent = SaContextUtils.safeHeader("User-Agent");
        ClientConfig client = findClient(safeClientId());
        authFacade.login(new LoginCommand(
                AuthConstants.GRANT_TYPE_PASSWORD, username, password, null, null, null, null,
                null, ClientType.ADMIN_WEB, ip, userAgent, null,
                Optional.ofNullable(client).map(ClientConfig::concurrent).orElse(null),
                Optional.ofNullable(client).map(ClientConfig::share).orElse(null),
                Optional.ofNullable(client).map(ClientConfig::maxLoginCount).orElse(null)));
        Optional.ofNullable(client)
                .map(ClientConfig::accessTokenTimeout)
                .filter(timeout -> timeout > 0)
                .ifPresent(StpUtil::renewTimeout);
        Object loginId = StpUtil.getLoginIdDefaultNull();
        if (ObjectUtil.isNull(loginId)) {
            throw new SaOAuth2Exception("登录失败");
        }
        return new PasswordAuthResult(loginId);
    }

    /**
     * 按 clientId 查客户端（SPI / clientId 缺席时返回空）。
     *
     * @param clientId 客户端标识
     * @return 配置或 null
     */
    @Nullable
    private ClientConfig findClient(@Nullable String clientId) {
        if (ObjectUtil.isNull(clientProvider) || StrUtil.isBlank(clientId)) {
            return null;
        }
        return clientProvider.findByClientId(clientId);
    }

    /**
     * 从当前请求安全读取 client_id。
     *
     * @return client_id 或 null
     */
    @Nullable
    private static String safeClientId() {
        try {
            return SaHolder.getRequest().getParam("client_id");
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
