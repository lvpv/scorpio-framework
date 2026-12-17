package com.lvpb.scorpio.framework.oauth.client;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.ClientTokenModel;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.data.model.request.ClientIdAndSecretModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.oauth2.data.resolver.SaOAuth2DataResolver;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import java.util.Map;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 包装官方 DataResolver：{@code private_key_jwt} 验签通过后，用登记 secret 通过官方
 * {@code checkClientSecret}（官方仍按 secret 比对）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class AssertionAwareDataResolver implements SaOAuth2DataResolver {

    private final SaOAuth2DataResolver delegate;

    /**
     * 创建实例。
     *
     * @param delegate 被委托对象
     */
    public AssertionAwareDataResolver(SaOAuth2DataResolver delegate) {
        this.delegate = delegate;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @return 结果
     */
    @Override
    public ClientIdAndSecretModel readClientIdAndSecret(SaRequest request) {
        Object verified = SaHolder.getStorage().get(ClientAssertionAuthenticator.STORAGE_CLIENT_ID);
        if (Objects.nonNull(verified) && (StringUtils.hasText(String.valueOf(verified)))) {
            String clientId = String.valueOf(verified);
            SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
            if (Objects.isNull(client)) {
                throw new SaOAuth2Exception("无效 client_id: " + clientId);
            }
            return new ClientIdAndSecretModel(clientId, client.getClientSecret());
        }
        return delegate.readClientIdAndSecret(request);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @return 文本
     */
    @Override
    public String readAccessToken(SaRequest request) {
        return delegate.readAccessToken(request);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @return 文本
     */
    @Override
    public String readClientToken(SaRequest request) {
        return delegate.readClientToken(request);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param req 请求
     * @param loginId 登录标识
     * @return 结果
     */
    @Override
    public RequestAuthModel readRequestAuthModel(SaRequest req, Object loginId) {
        return delegate.readRequestAuthModel(req, loginId);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param at 时间点
     * @return 键值结果
     */
    @Override
    public Map<String, Object> buildAccessTokenReturnValue(AccessTokenModel at) {
        return delegate.buildAccessTokenReturnValue(at);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param ct 客户端类型
     * @return 键值结果
     */
    @Override
    public Map<String, Object> buildClientTokenReturnValue(ClientTokenModel ct) {
        return delegate.buildClientTokenReturnValue(ct);
    }
}
