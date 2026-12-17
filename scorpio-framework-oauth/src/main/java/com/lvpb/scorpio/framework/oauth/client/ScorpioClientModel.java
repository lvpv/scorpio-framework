package com.lvpb.scorpio.framework.oauth.client;

import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import org.jspecify.annotations.Nullable;

import java.io.Serial;

/**
 * 扩展官方 {@link SaClientModel}：承载 Scorpio 会话并发策略（非 OAuth 协议字段）。
 *
 * <p>业务 {@code SaOAuth2DataLoader} 返回本类型后，{@link OauthClientPolicy} /
 * {@link com.lvpb.scorpio.framework.oauth.session.OauthSessionService} 在建会话时读取：
 * 非 null 覆盖全局 Sa-Token 配置，null 跟全局。</p>
 *
 * @author lvpb
 * @since 2026-12-09
 */
public class ScorpioClientModel extends SaClientModel {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 同端是否允许并发；null=跟全局 is-concurrent */
    @Nullable
    private Boolean concurrent;

    /** 是否共用 Token；null=跟全局 is-share */
    @Nullable
    private Boolean share;

    /** 同账号最大登录数；null=跟全局 maxLoginCount*/
    @Nullable
    private Integer maxLoginCount;

    /**
     * 客户端公钥 PEM（SPKI，{@code BEGIN PUBLIC KEY}），用于 {@code private_key_jwt}。
     */
    @Nullable
    private String clientPublicKeyPem;

    /**
     * 返回是否允许同端并发登录。未设置时跟全局。
     *
     * @return 是否成立
     */
    public @Nullable Boolean getConcurrent() {
        return concurrent;
    }

    /**
     * 设置是否允许同端并发登录。
     *
     * @param concurrent 并发
     * @return 当前对象，便于链式调用
     */
    public ScorpioClientModel setConcurrent(@Nullable Boolean concurrent) {
        this.concurrent = concurrent;
        return this;
    }

    /**
     * 返回是否共用令牌。未设置时跟全局。
     *
     * @return 是否成立
     */
    public @Nullable Boolean getShare() {
        return share;
    }

    /**
     * 设置是否共用令牌。
     *
     * @param share 共用令牌
     * @return 当前对象，便于链式调用
     */
    public ScorpioClientModel setShare(@Nullable Boolean share) {
        this.share = share;
        return this;
    }

    /**
     * 返回同账号最大登录数。未设置时跟全局。
     *
     * @return 数值
     */
    public @Nullable Integer getMaxLoginCount() {
        return maxLoginCount;
    }

    /**
     * 设置同账号最大登录数。
     *
     * @param maxLoginCount 上限登录数量
     * @return 当前对象，便于链式调用
     */
    public ScorpioClientModel setMaxLoginCount(@Nullable Integer maxLoginCount) {
        this.maxLoginCount = maxLoginCount;
        return this;
    }

    /**
     * 返回客户端公钥 PEM，供 private_key_jwt 验签。
     *
     * @return 文本
     */
    public @Nullable String getClientPublicKeyPem() {
        return clientPublicKeyPem;
    }

    /**
     * 设置客户端公钥 PEM。
     *
     * @param clientPublicKeyPem 客户端公钥键PEM
     * @return 当前对象，便于链式调用
     */
    public ScorpioClientModel setClientPublicKeyPem(@Nullable String clientPublicKeyPem) {
        this.clientPublicKeyPem = clientPublicKeyPem;
        return this;
    }
}
