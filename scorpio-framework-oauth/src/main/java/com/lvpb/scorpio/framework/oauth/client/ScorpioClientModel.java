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

    /** 同账号最大登录数；null=跟全局 maxLoginCount */
    @Nullable
    private Integer maxLoginCount;

    /**
     * 客户端公钥 PEM（SPKI，{@code BEGIN PUBLIC KEY}），用于 {@code private_key_jwt}。
     */
    @Nullable
    private String clientPublicKeyPem;

    public @Nullable Boolean getConcurrent() {
        return concurrent;
    }

    public ScorpioClientModel setConcurrent(@Nullable Boolean concurrent) {
        this.concurrent = concurrent;
        return this;
    }

    public @Nullable Boolean getShare() {
        return share;
    }

    public ScorpioClientModel setShare(@Nullable Boolean share) {
        this.share = share;
        return this;
    }

    public @Nullable Integer getMaxLoginCount() {
        return maxLoginCount;
    }

    public ScorpioClientModel setMaxLoginCount(@Nullable Integer maxLoginCount) {
        this.maxLoginCount = maxLoginCount;
        return this;
    }

    public @Nullable String getClientPublicKeyPem() {
        return clientPublicKeyPem;
    }

    public ScorpioClientModel setClientPublicKeyPem(@Nullable String clientPublicKeyPem) {
        this.clientPublicKeyPem = clientPublicKeyPem;
        return this;
    }
}
