package com.lvpb.scorpio.framework.oauth.pkce;

import cn.dev33.satoken.oauth2.data.generate.SaOAuth2DataGenerate;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.ClientTokenModel;
import cn.dev33.satoken.oauth2.data.model.CodeModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import java.util.List;
import java.util.Objects;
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

    /**
     * 创建实例。
     *
     * @param delegate 被委托对象
     * @param pkceService PKCE服务
     */
    public PkceDataGenerate(@NonNull SaOAuth2DataGenerate delegate, @NonNull OauthPkceService pkceService) {
        this.delegate = delegate;
        this.pkceService = pkceService;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param ra 请求属性
     * @return 结果
     */
    @Override
    public CodeModel generateCode(RequestAuthModel ra) {
        CodeModel codeModel = delegate.generateCode(ra);
        pkceService.bindAfterCodeIssued(Objects.isNull(codeModel) ? null : codeModel.code);
        return codeModel;
    }

    /**
     * 签发访问令牌。
     *
     * {@inheritDoc}
     *
     * @param code 编码
     * @return 结果
     */
    @Override
    public AccessTokenModel generateAccessToken(String code) {
        return delegate.generateAccessToken(code);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param refreshToken 刷新令牌
     * @return 结果
     */
    @Override
    public AccessTokenModel refreshAccessToken(String refreshToken) {
        return delegate.refreshAccessToken(refreshToken);
    }

    /**
     * 签发访问令牌。
     *
     * {@inheritDoc}
     *
     * @param ra 请求属性
     * @param isCreateRt 是否创建刷新令牌
     * @param consumer 消费方
     * @return 结果
     */
    @Override
    public AccessTokenModel generateAccessToken(
            RequestAuthModel ra, boolean isCreateRt, Consumer<AccessTokenModel> consumer) {
        return delegate.generateAccessToken(ra, isCreateRt, consumer);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param clientId 客户端标识
     * @param scopes 范围
     * @return 结果
     */
    @Override
    public ClientTokenModel generateClientToken(String clientId, List<String> scopes) {
        return delegate.generateClientToken(clientId, scopes);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param redirectUri 重定向地址
     * @param code 编码
     * @param state 状态
     * @return 文本
     */
    @Override
    public String buildRedirectUri(String redirectUri, String code, String state) {
        return delegate.buildRedirectUri(redirectUri, code, state);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param redirectUri 重定向地址
     * @param token 令牌
     * @param state 状态
     * @return 文本
     */
    @Override
    public String buildImplicitRedirectUri(String redirectUri, String token, String state) {
        return delegate.buildImplicitRedirectUri(redirectUri, token, state);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param state 状态
     */
    @Override
    public void checkState(String state) {
        delegate.checkState(state);
    }
}
