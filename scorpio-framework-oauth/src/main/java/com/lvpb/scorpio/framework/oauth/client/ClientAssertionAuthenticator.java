package com.lvpb.scorpio.framework.oauth.client;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.KeyUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTUtil;
import cn.hutool.jwt.signers.JWTSignerUtil;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import java.security.PublicKey;
import org.jspecify.annotations.Nullable;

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

    public static final String ASSERTION_TYPE_JWT_BEARER =
            "urn:ietf:params:oauth:client-assertion-type:jwt-bearer";

    /** SaStorage：断言已通过的 client_id */
    public static final String STORAGE_CLIENT_ID = "scorpio.oauth.assertion.client_id";

    /**
     * 若存在 client_assertion 则校验；返回解析出的 client_id（空表示未走本路径）。
     */
    public @Nullable String authenticateIfPresent(SaRequest request) {
        String assertionType = StrUtil.trim(request.getParam(OauthConstants.Param.CLIENT_ASSERTION_TYPE));
        String assertion = StrUtil.trim(request.getParam(OauthConstants.Param.CLIENT_ASSERTION));
        if (StrUtil.isBlank(assertion)) {
            return null;
        }
        if (StrUtil.isNotBlank(assertionType) && !ASSERTION_TYPE_JWT_BEARER.equals(assertionType)) {
            throw new SaOAuth2Exception("不支持的 client_assertion_type");
        }
        JWT jwt;
        try {
            jwt = JWTUtil.parseToken(assertion);
        } catch (Exception ex) {
            throw new SaOAuth2Exception("无效 client_assertion");
        }
        String clientId = firstNonBlank(
                stringClaim(jwt, "sub"),
                stringClaim(jwt, "iss"),
                StrUtil.trim(request.getParam(OauthConstants.Param.CLIENT_ID)));
        if (StrUtil.isBlank(clientId)) {
            throw new SaOAuth2Exception("client_assertion 缺少 sub/iss");
        }
        SaClientModel client = SaOAuth2Manager.getDataLoader().getClientModel(clientId);
        if (client == null) {
            throw new SaOAuth2Exception("无效 client_id: " + clientId);
        }
        PublicKey publicKey = resolvePublicKey(client);
        if (publicKey == null) {
            throw new SaOAuth2Exception("客户端未配置公钥，无法校验 private_key_jwt");
        }
        boolean ok;
        try {
            ok = jwt.setSigner(JWTSignerUtil.rs256(publicKey)).verify();
        } catch (Exception ex) {
            throw new SaOAuth2Exception("client_assertion 验签失败（签名校验异常，请确认公钥为 SPKI / BEGIN PUBLIC KEY）");
        }
        if (!ok) {
            throw new SaOAuth2Exception(
                    "client_assertion 验签失败（登记公钥与签发私钥不是一对；请重新保存本页公钥到客户端后再签发）");
        }
        validateClaims(jwt, clientId);
        SaHolder.getStorage().set(STORAGE_CLIENT_ID, clientId);
        return clientId;
    }

    private static void validateClaims(JWT jwt, String clientId) {
        String sub = stringClaim(jwt, "sub");
        String iss = stringClaim(jwt, "iss");
        if (StrUtil.isNotBlank(sub) && !clientId.equals(sub)) {
            throw new SaOAuth2Exception("client_assertion.sub 与 client_id 不一致");
        }
        if (StrUtil.isNotBlank(iss) && !clientId.equals(iss)) {
            throw new SaOAuth2Exception("client_assertion.iss 与 client_id 不一致");
        }
        Object exp = jwt.getPayload("exp");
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
        String pem = StrUtil.trim(scorpio.getClientPublicKeyPem());
        if (StrUtil.isBlank(pem)) {
            return null;
        }
        try {
            // 兼容粘贴成字面量 \n 的 PEM
            String normalized = pem
                    .replace("\\r\\n", "\n")
                    .replace("\\n", "\n")
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.decode(normalized);
            return KeyUtil.generateRSAPublicKey(der);
        } catch (Exception ex) {
            throw new SaOAuth2Exception("客户端公钥 PEM 无效");
        }
    }

    private static @Nullable String stringClaim(JWT jwt, String name) {
        Object value = jwt.getPayload(name);
        return value == null ? null : String.valueOf(value);
    }

    private static @Nullable String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
