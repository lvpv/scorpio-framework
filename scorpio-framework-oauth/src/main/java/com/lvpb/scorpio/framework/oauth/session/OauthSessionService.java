package com.lvpb.scorpio.framework.oauth.session;

import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.data.model.RefreshTokenModel;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.data.model.request.RequestAuthModel;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.SessionKeys;
import com.lvpb.scorpio.framework.auth.session.SessionLoginRequest;
import com.lvpb.scorpio.framework.auth.session.TokenSessionAttrs;
import com.lvpb.scorpio.framework.oauth.client.OauthClientPolicy;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import com.lvpb.scorpio.framework.oauth.spi.OauthAuthenticatedUser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * OAuth 第一方会话：登录建会话、refresh 发新票、按 refresh_token 绑定/吊销。
 *
 * <p>Sa≡AT（同值同寿=客户端 access）；记住我只写会话标记；同 refresh_token 为一次登录。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
@RequiredArgsConstructor
public class OauthSessionService {

    private final @NonNull AuthSession authSession;

    /**
     * 验身成功后建会话；AT 由调用方签发（与会话 token 互通）。
     *
     * @param clientId    客户端 ID（可空）
     * @param user        已验身用户
     * @param grantType   授权类型（审计透传）
     * @param rememberMe  仅写入 TokenSession，不拉长 TTL
     */
    public void establishSession(
            @Nullable String clientId,
            @NonNull OauthAuthenticatedUser user,
            @NonNull String grantType,
            boolean rememberMe) {
        String cid = StrUtil.trim(clientId);
        long accessSeconds = OauthClientPolicy.accessSeconds(cid);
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
                null,
                null));
        writeRememberMe(rememberMe);
    }

    /**
     * refresh_token 换票：新建 Sa 会话（新 token 值），TTL=access；不踢同 refresh 下旧票。
     *
     * @param refreshToken 官方 RefreshTokenModel
     * @return 新 Sa token（即新 AT 值）
     */
    public @NonNull String establishSessionForRefresh(@NonNull RefreshTokenModel refreshToken) {
        Long userId = LoginIds.parseUserId(refreshToken.loginId);
        if (ObjectUtil.isNull(userId)) {
            throw new IllegalStateException("refresh_token 缺少 loginId");
        }
        String clientId = StrUtil.trim(refreshToken.clientId);
        Map<String, Object> extra =
                ObjectUtil.defaultIfNull(refreshToken.extraData, Map.of());
        String username = OauthTokenExtra.username(extra);
        Long tenantId = OauthTokenExtra.tenantId(extra);
        boolean rememberMe = OauthTokenExtra.rememberMe(extra);
        String loginIp = OauthTokenExtra.loginIp(extra);
        Long loginTime = OauthTokenExtra.loginTime(extra);
        long accessSeconds = OauthClientPolicy.accessSeconds(clientId);
        // concurrent + 不共享 + 不顶号：保留同 refresh 下尚未过期的旧 AT
        authSession.login(new SessionLoginRequest(
                userId,
                tenantId,
                StrUtil.emptyToNull(clientId),
                ClientType.ADMIN_WEB,
                loginIp,
                null,
                username,
                OauthGrantTypes.REFRESH_TOKEN,
                Boolean.TRUE,
                Boolean.FALSE,
                -1,
                accessSeconds,
                null,
                null));
        writeRememberMe(rememberMe);
        restoreLoginAuditAttrs(loginIp, loginTime);
        String token = StpUtil.getTokenValue();
        if (StrUtil.isBlank(token)) {
            throw new IllegalStateException("刷新建会话失败：无 token");
        }
        return token;
    }

    /**
     * 自定义 grant：会话已建立后签发 AT/RT，并绑定 refresh_token。
     */
    public @NonNull AccessTokenModel issueAccessToken(
            @NonNull String clientId,
            @NonNull Object loginId,
            @Nullable List<String> scopes,
            @NonNull String grantType) {
        RequestAuthModel requestAuthModel = new RequestAuthModel();
        requestAuthModel.clientId = clientId;
        requestAuthModel.loginId = loginId;
        requestAuthModel.scopes = resolveScopes(clientId, scopes);
        requestAuthModel.redirectUri = firstRedirectUri(clientId);
        AccessTokenModel accessTokenModel = SaOAuth2Manager.getDataGenerate()
                .generateAccessToken(requestAuthModel, true, model -> model.grantType = grantType);
        bindRefreshToken(accessTokenModel);
        return accessTokenModel;
    }

    /**
     * 将 refresh_token 写入 TokenSession，并把会话快照写入 AT/RT extra。
     */
    public void bindRefreshToken(@Nullable AccessTokenModel accessToken) {
        if (ObjectUtil.isNull(accessToken) || StrUtil.isBlank(accessToken.accessToken)) {
            return;
        }
        fillAccessTokenExtraFromSession(accessToken);
        if (StrUtil.isNotBlank(accessToken.refreshToken)) {
            writeRefreshTokenToSession(accessToken.accessToken, accessToken.refreshToken);
            persistRefreshExtra(accessToken);
        }
    }

    /** 注销当前登录对应的 refresh_token 下全部 Sa/AT。 */
    public void revokeCurrentRefreshToken() {
        if (!StpUtil.isLogin()) {
            return;
        }
        String refreshToken = readRefreshToken(StpUtil.getTokenValue());
        if (StrUtil.isBlank(refreshToken)) {
            authSession.logout();
            return;
        }
        revokeByRefreshToken(refreshToken, StpUtil.getLoginIdAsLong());
    }

    /**
     * 按 access/Sa token 尽量吊销其绑定的 refresh_token（SSO 废中心会话后防止管理台静默 refresh 续命）。
     *
     * @param accessToken Sa≡AT；可空则忽略
     * @param userIdHint  已知 userId
     */
    public void revokeByAccessToken(@Nullable String accessToken, @Nullable Long userIdHint) {
        if (StrUtil.isBlank(accessToken)) {
            return;
        }
        String refreshToken = readRefreshToken(accessToken);
        if (StrUtil.isBlank(refreshToken)) {
            AccessTokenModel at = SaOAuth2Manager.getDao().getAccessToken(accessToken.trim());
            if (ObjectUtil.isNotNull(at)) {
                refreshToken = at.refreshToken;
            }
        }
        if (StrUtil.isNotBlank(refreshToken)) {
            revokeByRefreshToken(refreshToken, userIdHint);
        }
    }

    /**
     * 按 refresh_token 吊销一次登录（在线踢人 / 登出）。
     *
     * @param refreshToken refresh_token 值
     * @param userIdHint   已知 userId 时可省一次 RT 查询
     */
    public void revokeByRefreshToken(@NonNull String refreshToken, @Nullable Long userIdHint) {
        String rt = StrUtil.trim(refreshToken);
        if (StrUtil.isBlank(rt)) {
            return;
        }
        Long userId = userIdHint;
        if (ObjectUtil.isNull(userId)) {
            RefreshTokenModel model = SaOAuth2Manager.getDao().getRefreshToken(rt);
            if (ObjectUtil.isNotNull(model)) {
                userId = LoginIds.parseUserId(model.loginId);
            }
        }
        if (ObjectUtil.isNotNull(userId)) {
            List<String> tokens = StpUtil.getTokenValueListByLoginId(userId);
            if (CollUtil.isNotEmpty(tokens)) {
                for (String token : tokens) {
                    if (rt.equals(readRefreshToken(token))) {
                        try {
                            StpUtil.logoutByTokenValue(token);
                        } catch (RuntimeException ignored) {
                            // 继续清其余票
                        }
                    }
                }
            }
        }
        deleteOauthTokensByRefresh(rt);
    }

    /**
     * 从 TokenSession 读绑定的 refresh_token。
     *
     * @param tokenValue Sa/AT 值
     * @return refresh_token；未绑定或已失效为 null
     */
    @Nullable
    public static String readRefreshToken(@Nullable String tokenValue) {
        if (StrUtil.isBlank(tokenValue)) {
            return null;
        }
        try {
            return TokenSessionAttrs.refreshToken(StpUtil.getTokenSessionByToken(tokenValue));
        } catch (IllegalStateException ex) {
            // 类型约定破坏：向上抛
            throw ex;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 把当前 TokenSession 快照按 {@link OauthTokenExtra} 约定写入 AT.extraData（供 RT 继承）。 */
    public static void fillAccessTokenExtraFromSession(@NonNull AccessTokenModel accessToken) {
        if (!StpUtil.isLogin()) {
            return;
        }
        Object current = StpUtil.getLoginIdDefaultNull();
        if (ObjectUtil.isNull(current)
                || !StrUtil.equals(String.valueOf(current), String.valueOf(accessToken.loginId))) {
            return;
        }
        SaSession session = StpUtil.getTokenSession();
        if (ObjectUtil.isNull(session)) {
            return;
        }
        Map<String, Object> extra = ObjectUtil.isNotNull(accessToken.extraData)
                ? new HashMap<>(accessToken.extraData)
                : new HashMap<>();
        OauthTokenExtra.putUsername(extra, TokenSessionAttrs.username(session));
        OauthTokenExtra.putTenantId(extra, TokenSessionAttrs.tenantId(session));
        OauthTokenExtra.putClientId(extra, TokenSessionAttrs.clientId(session));
        OauthTokenExtra.putUserId(extra, TokenSessionAttrs.userId(session));
        OauthTokenExtra.putRememberMe(extra, TokenSessionAttrs.rememberMe(session));
        OauthTokenExtra.putLoginIp(extra, readSessionLoginIp(session));
        OauthTokenExtra.putLoginTime(extra, readSessionLoginTime(session));
        accessToken.extraData = extra;
    }

    private void persistRefreshExtra(@NonNull AccessTokenModel accessToken) {
        if (StrUtil.isBlank(accessToken.refreshToken) || ObjectUtil.isNull(accessToken.extraData)) {
            return;
        }
        RefreshTokenModel rt = SaOAuth2Manager.getDao().getRefreshToken(accessToken.refreshToken);
        if (ObjectUtil.isNull(rt)) {
            return;
        }
        Map<String, Object> merged = ObjectUtil.isNotNull(rt.extraData)
                ? new HashMap<>(rt.extraData)
                : new HashMap<>();
        merged.putAll(accessToken.extraData);
        rt.extraData = merged;
        SaOAuth2Manager.getDao().saveRefreshToken(rt);
    }

    private static void writeRefreshTokenToSession(
            @NonNull String tokenValue, @NonNull String refreshToken) {
        try {
            SaSession session = StpUtil.getTokenSessionByToken(tokenValue);
            if (ObjectUtil.isNotNull(session)) {
                TokenSessionAttrs.setRefreshToken(session, refreshToken);
            }
        } catch (RuntimeException ignored) {
            // ignore
        }
        try {
            if (StpUtil.isLogin() && StrUtil.equals(StpUtil.getTokenValue(), tokenValue)) {
                SaSession current = StpUtil.getTokenSession();
                if (ObjectUtil.isNotNull(current)) {
                    TokenSessionAttrs.setRefreshToken(current, refreshToken);
                }
            }
        } catch (RuntimeException ignored) {
            // ignore
        }
    }

    private static void deleteOauthTokensByRefresh(@NonNull String refreshToken) {
        RefreshTokenModel rt = SaOAuth2Manager.getDao().getRefreshToken(refreshToken);
        if (ObjectUtil.isNotNull(rt)
                && ObjectUtil.isNotNull(rt.loginId)
                && StrUtil.isNotBlank(rt.clientId)) {
            List<String> accessTokens = SaOAuth2Manager.getDao()
                    .getAccessTokenValueList_FromAdjustAfter(rt.clientId, rt.loginId);
            if (CollUtil.isNotEmpty(accessTokens)) {
                for (String at : accessTokens) {
                    AccessTokenModel model = SaOAuth2Manager.getDao().getAccessToken(at);
                    if (ObjectUtil.isNotNull(model) && refreshToken.equals(model.refreshToken)) {
                        SaOAuth2Manager.getDao().deleteAccessToken(at);
                    }
                }
            }
        }
        SaOAuth2Manager.getDao().deleteRefreshToken(refreshToken);
    }

    private static @NonNull List<String> resolveScopes(
            @NonNull String clientId, @Nullable List<String> requestScopes) {
        if (CollUtil.isNotEmpty(requestScopes)) {
            return new ArrayList<>(requestScopes);
        }
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (ObjectUtil.isNotNull(client) && CollUtil.isNotEmpty(client.getContractScopes())) {
            return new ArrayList<>(client.getContractScopes());
        }
        return List.of(OauthConstants.Scope.PROFILE);
    }

    private static @NonNull String firstRedirectUri(@NonNull String clientId) {
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (ObjectUtil.isNull(client) || CollUtil.isEmpty(client.getAllowRedirectUris())) {
            return "http://127.0.0.1/oauth/callback";
        }
        String first = client.getAllowRedirectUris().getFirst();
        return StrUtil.blankToDefault(first, "http://127.0.0.1/oauth/callback");
    }

    private static void writeRememberMe(boolean rememberMe) {
        try {
            SaSession session = StpUtil.getTokenSession();
            if (ObjectUtil.isNotNull(session)) {
                TokenSessionAttrs.setRememberMe(session, rememberMe);
            }
        } catch (RuntimeException ignored) {
            // ignore
        }
    }

    /** refresh 换票后强制还原首次登录 IP/时间（覆盖 setByNull 回落值）。 */
    private static void restoreLoginAuditAttrs(@Nullable String loginIp, @Nullable Long loginTime) {
        try {
            SaSession session = StpUtil.getTokenSession();
            if (ObjectUtil.isNull(session)) {
                return;
            }
            if (StrUtil.isNotBlank(loginIp)) {
                session.set(SessionKeys.LOGIN_IP, loginIp.trim());
            }
            if (ObjectUtil.isNotNull(loginTime)) {
                session.set(SessionKeys.LOGIN_TIME, loginTime);
            }
        } catch (RuntimeException ignored) {
            // ignore
        }
    }

    @Nullable
    private static String readSessionLoginIp(@Nullable SaSession session) {
        if (ObjectUtil.isNull(session)) {
            return null;
        }
        Object value = session.get(SessionKeys.LOGIN_IP);
        return ObjectUtil.isNull(value) ? null : StrUtil.trim(String.valueOf(value));
    }

    @Nullable
    private static Long readSessionLoginTime(@Nullable SaSession session) {
        if (ObjectUtil.isNull(session)) {
            return null;
        }
        Object value = session.get(SessionKeys.LOGIN_TIME);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
