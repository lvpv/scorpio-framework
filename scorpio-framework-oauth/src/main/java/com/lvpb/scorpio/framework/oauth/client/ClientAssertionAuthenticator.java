package com.lvpb.scorpio.framework.oauth.client;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.jwt.OauthRs256Jwt;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 客户端认证：支持 {@code private_key_jwt}（RFC 7523）。
 *
 * <p>请求带 {@code client_assertion} 时用客户端登记公钥验签，
 * 并把 client_id 写入 {@link SaHolder#getStorage()}，供
 * {@link com.lvpb.scorpio.framework.oauth.client.AssertionAwareDataResolver} 注入真实 secret。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class ClientAssertionAuthenticator {

    /** 本类使用的固定取值。 */
    public static final String ASSERTION_TYPE_JWT_BEARER =
            "urn:ietf:params:oauth:client-assertion-type:jwt-bearer";

    /** SaStorage：断言已通过的 client_id */
    public static final String STORAGE_CLIENT_ID = "scorpio.oauth.assertion.client_id";

    /**
     * 若存在 client_assertion 则校验；返回解析出的 client_id（空表示未走本路径）。
     *
     * @param request 请求
     * @return 文本
     */
    public @Nullable String authenticateIfPresent(SaRequest request) {
        String assertionType = trim(request.getParam(OauthConstants.Param.CLIENT_ASSERTION_TYPE));
        String assertion = trim(request.getParam(OauthConstants.Param.CLIENT_ASSERTION));
        if (!StringUtils.hasText(assertion)) {
            return null;
        }
        if (StringUtils.hasText(assertionType)
                && !ASSERTION_TYPE_JWT_BEARER.equals(assertionType)) {
            throw new SaOAuth2Exception("不支持的 client_assertion_type");
        }
        Map<String, Object> unverified = OauthRs256Jwt.parsePayload(assertion);
        if (Objects.isNull(unverified)) {
            throw new SaOAuth2Exception("无效 client_assertion");
        }
        String clientId = firstNonBlank(
                stringClaim(unverified, "sub"),
                stringClaim(unverified, "iss"),
                trim(request.getParam(OauthConstants.Param.CLIENT_ID)));
        if (!StringUtils.hasText(clientId)) {
            throw new SaOAuth2Exception("client_assertion 缺少 sub/iss");
        }
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (Objects.isNull(client)) {
            throw new SaOAuth2Exception("无效 client_id: " + clientId);
        }
        PublicKey publicKey = resolvePublicKey(client);
        if (Objects.isNull(publicKey)) {
            throw new SaOAuth2Exception("客户端未配置公钥，无法校验 private_key_jwt");
        }
        OauthRs256Jwt.Parsed jwt = OauthRs256Jwt.verify(assertion, publicKey);
        if (Objects.isNull(jwt)) {
            throw new SaOAuth2Exception(
                    "client_assertion 验签失败（登记公钥与签发私钥不是一对；请重新保存本页公钥到客户端后再签发）");
        }
        validateClaims(jwt.payload(), clientId);
        SaHolder.getStorage().set(STORAGE_CLIENT_ID, clientId);
        return clientId;
    }

    private static void validateClaims(Map<String, Object> payload, String clientId) {
        String sub = stringClaim(payload, "sub");
        String iss = stringClaim(payload, "iss");
        if (StringUtils.hasText(sub) && !clientId.equals(sub)) {
            throw new SaOAuth2Exception("client_assertion.sub 与 client_id 不一致");
        }
        if (StringUtils.hasText(iss) && !clientId.equals(iss)) {
            throw new SaOAuth2Exception("client_assertion.iss 与 client_id 不一致");
        }
        Object exp = payload.get("exp");
        if (exp instanceof Number number) {
            long expSec = number.longValue();
            long nowSec = System.currentTimeMillis() / 1000L;
            if (expSec > 1_000_000_000_000L) {
                expSec = expSec / 1000L;
            }
            if (expSec < nowSec) {
                throw new SaOAuth2Exception("client_assertion 已过期");
            }
        }
    }

    private static @Nullable PublicKey resolvePublicKey(SaClientModel client) {
        if (!(client instanceof ScorpioClientModel scorpio)) {
            return null;
        }
        String pem = trim(scorpio.getClientPublicKeyPem());
        if (!StringUtils.hasText(pem)) {
            return null;
        }
        try {
            String normalized = pem
                    .replace("\\r\\n", "\n")
                    .replace("\\n", "\n")
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(normalized);
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new SaOAuth2Exception("客户端公钥 PEM 无效");
        }
    }

    private static @Nullable String stringClaim(Map<String, Object> payload, String name) {
        Object value = payload.get(name);
        return Objects.isNull(value) ? null : String.valueOf(value);
    }

    private static @Nullable String firstNonBlank(String... values) {
        if (Objects.isNull(values)) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private static @Nullable String trim(@Nullable String value) {
        return Objects.isNull(value) ? null : value.trim();
    }
}
