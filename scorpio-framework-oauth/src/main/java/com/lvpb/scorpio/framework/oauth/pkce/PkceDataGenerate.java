package com.lvpb.scorpio.framework.oauth.pkce;

import cn.dev33.satoken.oauth2.data.generate.SaOAuth2DataGenerate;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.ClientTokenModel;
import cn.dev33.satoken.oauth2.data.model.CodeModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.NonNull;

/**
 * 包装官方 {@link SaOAuth2DataGenerate}：生成授权码后绑定 PKCE challenge。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class PkceDataGenerate implements SaOAuth2DataGenerate {

    private final SaOAuth2DataGenerate delegate;
    private final OauthPkceService pkceService;

    public PkceDataGenerate(@NonNull SaOAuth2DataGenerate delegate, @NonNull OauthPkceService pkceService) {
        this.delegate = delegate;
        this.pkceService = pkceService;
    }

    @Override
    public CodeModel generateCode(RequestAuthModel ra) {
        CodeModel codeModel = delegate.generateCode(ra);
        pkceService.bindAfterCodeIssued(codeModel == null ? null : codeModel.code);
        return codeModel;
    }

    @Override
    public AccessTokenModel generateAccessToken(String code) {
        return delegate.generateAccessToken(code);
    }

    @Override
    public AccessTokenModel refreshAccessToken(String refreshToken) {
        return delegate.refreshAccessToken(refreshToken);
    }

    @Override
    public AccessTokenModel generateAccessToken(
            RequestAuthModel ra, boolean isCreateRt, Consumer<AccessTokenModel> consumer) {
        return delegate.generateAccessToken(ra, isCreateRt, consumer);
    }

    @Override
    public ClientTokenModel generateClientToken(String clientId, List<String> scopes) {
        return delegate.generateClientToken(clientId, scopes);
    }

    @Override
    public String buildRedirectUri(String redirectUri, String code, String state) {
        return delegate.buildRedirectUri(redirectUri, code, state);
    }

    @Override
    public String buildImplicitRedirectUri(String redirectUri, String token, String state) {
        return delegate.buildImplicitRedirectUri(redirectUri, token, state);
    }

    @Override
    public void checkState(String state) {
        delegate.checkState(state);
    }
}
