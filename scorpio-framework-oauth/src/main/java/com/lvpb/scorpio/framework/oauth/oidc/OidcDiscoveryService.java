package com.lvpb.scorpio.framework.oauth.oidc;

import cn.dev33.satoken.context.SaHolder;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * OIDC Discovery（OpenID Provider Metadata）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class OidcDiscoveryService {

    private final ScorpioOauthProperties properties;

    /**
     * 创建实例。
     *
     * @param properties 配置
     */
    public OidcDiscoveryService(ScorpioOauthProperties properties) {
        this.properties = properties;
    }

    /**
     * 组装 OIDC 发现文档。
     *
     * @return 键值结果
     */
    public Map<String, Object> document() {
        ScorpioOauthProperties.Oidc oidc = properties.getOidc();
        String issuer = resolveIssuer();
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("issuer", issuer);
        doc.put("authorization_endpoint", issuer + OauthConstants.Path.AUTHORIZE);
        doc.put("token_endpoint", issuer + OauthConstants.Path.TOKEN);
        doc.put("userinfo_endpoint", issuer + OauthConstants.Path.USERINFO);
        doc.put("revocation_endpoint", issuer + OauthConstants.Path.REVOKE);
        doc.put("introspection_endpoint", issuer + OauthConstants.Path.INTROSPECT);
        doc.put("jwks_uri", issuer + oidc.getJwksPath());
        if (properties.getDevice().isEnabled()) {
            doc.put("device_authorization_endpoint", issuer + OauthConstants.Path.DEVICE_AUTHORIZATION);
        }
        doc.put("response_types_supported", List.of("code", "token"));
        List<String> grants = new ArrayList<>(List.of(
                OauthGrantTypes.AUTHORIZATION_CODE,
                OauthGrantTypes.REFRESH_TOKEN,
                OauthGrantTypes.PASSWORD,
                OauthGrantTypes.CLIENT_CREDENTIALS,
                OauthGrantTypes.IMPLICIT,
                OauthGrantTypes.SMS_CODE,
                OauthGrantTypes.QR_CODE,
                OauthGrantTypes.SOCIAL));
        if (properties.getDevice().isEnabled()) {
            grants.add(OauthGrantTypes.DEVICE_CODE);
        }
        doc.put("grant_types_supported", grants);
        doc.put("subject_types_supported", List.of("public"));
        doc.put("id_token_signing_alg_values_supported", List.of("RS256"));
        doc.put("scopes_supported", List.of(
                "openid", "profile", "email", "phone", "oidc", "userid", "userinfo", "unionid"));
        doc.put("token_endpoint_auth_methods_supported", List.of(
                "client_secret_post", "client_secret_basic", "private_key_jwt"));
        doc.put("token_endpoint_auth_signing_alg_values_supported", List.of("RS256"));
        doc.put("code_challenge_methods_supported", List.of("S256", "plain"));
        doc.put("claims_supported", List.of(
                "sub", "iss", "aud", "exp", "iat", "auth_time", "nonce", "azp",
                "name", "nickname", "picture", "email", "phone_number", "username"));
        return doc;
    }

    /**
     * 解析签发者标识。
     *
     * @return 文本
     */
    public String resolveIssuer() {
        ScorpioOauthProperties.Oidc oidc = properties.getOidc();
        if ((StringUtils.hasText(oidc.getIssuer()))) {
            return stripTrailingSlash(oidc.getIssuer().trim());
        }
        try {
            String url = SaHolder.getRequest().getUrl();
            int scheme = url.indexOf("://");
            if (scheme < 0) {
                return url;
            }
            int pathStart = url.indexOf('/', scheme + 3);
            return pathStart > 0 ? url.substring(0, pathStart) : url;
        } catch (Exception ignored) {
            return "http://127.0.0.1";
        }
    }

    private static String stripTrailingSlash(@Nullable String value) {
        if ((!StringUtils.hasText(value))) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
