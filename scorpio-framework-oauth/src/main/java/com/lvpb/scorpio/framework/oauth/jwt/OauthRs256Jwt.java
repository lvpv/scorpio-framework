package com.lvpb.scorpio.framework.oauth.jwt;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 最小 RS256 JWT（签发 / 验签），替代 hutool-jwt——oauth 不引入第二套 JWT 库。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public final class OauthRs256Jwt {

    private OauthRs256Jwt() {
    }

    /**
     * 签发紧凑 JWT。
     *
     * @param headers 头（含 alg/typ/kid）
     * @param claims  载荷
     * @param privateKey RSA 私钥
     * @return header.payload.signature
     */
    public static @NonNull String sign(
            @NonNull Map<String, Object> headers,
            @NonNull Map<String, Object> claims,
            @NonNull PrivateKey privateKey) {
        try {
            String headerJson = JsonUtils.toJson(headers);
            String payloadJson = JsonUtils.toJson(claims);
            String signingInput = b64Url(headerJson.getBytes(StandardCharsets.UTF_8))
                    + "."
                    + b64Url(payloadJson.getBytes(StandardCharsets.UTF_8));
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + b64Url(signature.sign());
        } catch (Exception ex) {
            throw new IllegalStateException("RS256 JWT 签发失败", ex);
        }
    }

    /**
     * 解析并验签；失败返回 null。
     *
     * @param compact 紧凑序列
     * @param publicKey 公钥键
     * @return 结果
     */
    public static @Nullable Parsed verify(@NonNull String compact, @NonNull PublicKey publicKey) {
        String[] parts = compact.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            if (!signature.verify(Base64.getUrlDecoder().decode(pad(parts[2])))) {
                return null;
            }
            Map<String, Object> header = JsonUtils.toMap(
                    new String(Base64.getUrlDecoder().decode(pad(parts[0])), StandardCharsets.UTF_8));
            Map<String, Object> payload = JsonUtils.toMap(
                    new String(Base64.getUrlDecoder().decode(pad(parts[1])), StandardCharsets.UTF_8));
            return new Parsed(header, payload);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 仅解析载荷（不验签——调用方先 verify）。
     *
     * @param compact 紧凑序列
     * @return 键值结果
     */
    public static @Nullable Map<String, Object> parsePayload(@NonNull String compact) {
        String[] parts = compact.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            return JsonUtils.toMap(
                    new String(Base64.getUrlDecoder().decode(pad(parts[1])), StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return null;
        }
    }

    private static String b64Url(byte[] raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private static String pad(String b64) {
        int mod = b64.length() % 4;
        if (mod == 0) {
            return b64;
        }
        return b64 + "====".substring(mod);
    }

    /**
     * 已验签 JWT。
     *
     * @param header  头
     * @param payload 载荷
     */
    public record Parsed(@NonNull Map<String, Object> header, @NonNull Map<String, Object> payload) {
        /**
         * 按名称读取声明。
         *
         * @param name 名称
         * @return 结果
         */
        public @Nullable Object claim(String name) {
            return payload.get(name);
        }
    }

    /**
     * 默认 RS256 头。
     *
     * @param kid 密钥标识
     * @return 键值结果
     */
    public static @NonNull Map<String, Object> rs256Header(@Nullable String kid) {
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("alg", "RS256");
        headers.put("typ", "JWT");
        if (StringUtils.hasText(kid)) {
            headers.put("kid", kid);
        }
        return headers;
    }
}
