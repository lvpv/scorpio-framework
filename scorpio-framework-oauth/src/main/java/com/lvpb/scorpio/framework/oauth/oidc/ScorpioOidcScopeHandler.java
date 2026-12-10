package com.lvpb.scorpio.framework.oauth.oidc;

import cn.dev33.satoken.oauth2.data.model.oidc.IdTokenModel;
import cn.dev33.satoken.oauth2.scope.handler.OidcScopeHandler;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserInfoLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * OIDC scope 处理器：RSA 签发 id_token，并可经 {@link OauthUserInfoLoader} 追加标准 claims。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class ScorpioOidcScopeHandler extends OidcScopeHandler {

    private final OidcKeyService keyService;
    private final ObjectProvider<OauthUserInfoLoader> userInfoLoaders;

    public ScorpioOidcScopeHandler(
            OidcKeyService keyService, ObjectProvider<OauthUserInfoLoader> userInfoLoaders) {
        this.keyService = keyService;
        this.userInfoLoaders = userInfoLoaders;
    }

    @Override
    public IdTokenModel workExtraData(IdTokenModel idToken) {
        OauthUserInfoLoader loader = userInfoLoaders.getIfAvailable();
        if (ObjectUtil.isNull(loader)) {
            return idToken;
        }
        Long userId = LoginIds.parseUserId(idToken.sub);
        if (ObjectUtil.isNull(userId) || userId <= 0L) {
            return idToken;
        }
        Map<String, Object> claims = loader.load(userId, List.of("openid", "profile", "oidc"));
        if (ObjectUtil.isNull(claims) || claims.isEmpty()) {
            return idToken;
        }
        if (ObjectUtil.isNull(idToken.extraData)) {
            idToken.extraData = new LinkedHashMap<>();
        }
        claims.forEach((key, value) -> {
            if (StrUtil.isNotBlank(key) && ObjectUtil.isNotNull(value) && !isReserved(key)) {
                idToken.extraData.put(key, value);
            }
        });
        return idToken;
    }

    @Override
    public String generateJwtIdToken(IdTokenModel idToken) {
        Map<String, Object> map = convertIdTokenToMap(idToken);
        return keyService.signIdToken(map);
    }

    private static boolean isReserved(@Nullable String key) {
        if (StrUtil.isBlank(key)) {
            return true;
        }
        return switch (key) {
            case "iss", "sub", "aud", "exp", "iat", "auth_time", "nonce", "acr", "amr", "azp" -> true;
            default -> false;
        };
    }
}
