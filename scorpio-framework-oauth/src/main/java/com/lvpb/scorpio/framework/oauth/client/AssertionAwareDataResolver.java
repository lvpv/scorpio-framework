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
import cn.hutool.core.util.StrUtil;
import java.util.Map;

/**
 * 包装官方 DataResolver：{@code private_key_jwt} 验签通过后，用登记 secret 通过官方
 * {@code checkClientSecret}（官方仍按 secret 比对）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class AssertionAwareDataResolver implements SaOAuth2DataResolver {

    private final SaOAuth2DataResolver delegate;

    public AssertionAwareDataResolver(SaOAuth2DataResolver delegate) {
        this.delegate = delegate;
    }

    @Override
    public ClientIdAndSecretModel readClientIdAndSecret(SaRequest request) {
        Object verified = SaHolder.getStorage().get(ClientAssertionAuthenticator.STORAGE_CLIENT_ID);
        if (verified != null && StrUtil.isNotBlank(String.valueOf(verified))) {
            String clientId = String.valueOf(verified);
            SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
            if (client == null) {
                throw new SaOAuth2Exception("无效 client_id: " + clientId);
            }
            return new ClientIdAndSecretModel(clientId, client.getClientSecret());
        }
        return delegate.readClientIdAndSecret(request);
    }

    @Override
    public String readAccessToken(SaRequest request) {
        return delegate.readAccessToken(request);
    }

    @Override
    public String readClientToken(SaRequest request) {
        return delegate.readClientToken(request);
    }

    @Override
    public RequestAuthModel readRequestAuthModel(SaRequest req, Object loginId) {
        return delegate.readRequestAuthModel(req, loginId);
    }

    @Override
    public Map<String, Object> buildAccessTokenReturnValue(AccessTokenModel at) {
        return delegate.buildAccessTokenReturnValue(at);
    }

    @Override
    public Map<String, Object> buildClientTokenReturnValue(ClientTokenModel ct) {
        return delegate.buildClientTokenReturnValue(ct);
    }
}
