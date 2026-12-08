package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.session.SessionLoginRequest;
import com.lvpb.scorpio.framework.oauth.client.OauthClientPolicy;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 各 grant 共用：建 AuthSession（deviceType=clientId）后由官方 generateAccessToken 发互通 AT。
 */
@RequiredArgsConstructor
public class GrantLoginSupport {

    private final @NonNull AuthSession authSession;

    /**
     * 验身成功后写入会话；AT 由调用方 {@code generateAccessToken} 签发（与会话 token 互通）。
     */
    public void establishSession(
            @Nullable String clientId,
            @NonNull OauthAuthenticatedUser user,
            @NonNull String grantType,
            boolean rememberMe) {
        String cid = StrUtil.trim(clientId);
        long accessSeconds = OauthClientPolicy.accessSeconds(cid);
        // 客户端非 null 覆盖全局；null 由 AuthSession 不写 SaLoginParameter → 跟全局
        OauthClientPolicy.SessionConcurrency concurrency = OauthClientPolicy.sessionConcurrency(cid);
        authSession.login(new SessionLoginRequest(
                user.userId(),
                null,
                StrUtil.emptyToNull(cid),
                ClientType.ADMIN_WEB,
                null,
                null,
                user.username(),
                grantType,
                concurrency.concurrent(),
                concurrency.share(),
                concurrency.maxLoginCount(),
                accessSeconds,
                null));
        markRememberMe(rememberMe);
        if (rememberMe && StrUtil.isNotBlank(cid)) {
            long refreshSeconds = OauthClientPolicy.refreshSeconds(cid);
            if (refreshSeconds != 0L) {
                StpUtil.renewTimeout(refreshSeconds);
            }
        }
    }

    /**
     * 自定义 grant：会话已建立后签发 AT/RT。
     */
    public @NonNull AccessTokenModel issueAccessToken(
            @NonNull String clientId,
            @NonNull Object loginId,
            @Nullable List<String> scopes,
            @NonNull String grantType) {
        RequestAuthModel ra = new RequestAuthModel();
        ra.clientId = clientId;
        ra.loginId = loginId;
        ra.scopes = resolveScopes(clientId, scopes);
        ra.redirectUri = firstRedirectUri(clientId);
        return SaOAuth2Manager.getDataGenerate()
                .generateAccessToken(ra, true, at -> at.grantType = grantType);
    }

    public static boolean readRememberMe(@Nullable String raw) {
        if (StrUtil.isBlank(raw)) {
            return false;
        }
        return "1".equals(raw) || "true".equalsIgnoreCase(raw.trim());
    }

    private static @NonNull List<String> resolveScopes(
            @NonNull String clientId, @Nullable List<String> requestScopes) {
        if (CollUtil.isNotEmpty(requestScopes)) {
            return new ArrayList<>(requestScopes);
        }
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (Objects.nonNull(client) && CollUtil.isNotEmpty(client.getContractScopes())) {
            return new ArrayList<>(client.getContractScopes());
        }
        return List.of(OauthConstants.Scope.PROFILE);
    }

    private static @NonNull String firstRedirectUri(@NonNull String clientId) {
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (Objects.isNull(client) || CollUtil.isEmpty(client.getAllowRedirectUris())) {
            return "http://127.0.0.1/oauth/callback";
        }
        String first = client.getAllowRedirectUris().getFirst();
        return StrUtil.blankToDefault(first, "http://127.0.0.1/oauth/callback");
    }

    private static void markRememberMe(boolean rememberMe) {
        try {
            SaSession session = StpUtil.getTokenSession();
            if (Objects.nonNull(session)) {
                session.set(OauthConstants.Field.REMEMBER_ME, rememberMe);
            }
        } catch (RuntimeException ignored) {
            // ignore
        }
    }
}
