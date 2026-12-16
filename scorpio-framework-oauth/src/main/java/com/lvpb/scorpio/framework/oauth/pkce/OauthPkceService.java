package com.lvpb.scorpio.framework.oauth.pkce;

import java.util.Objects;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.error.SaOAuth2ErrorCode;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 授权码 PKCE（RFC 7636，仅 S256 / plain）。
 *
 * <p>challenge 与 code 同寿，存 Sa-Token Dao（随 Redis/内存 Dao）。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class OauthPkceService {

    private static final String KEY_PREFIX = "scorpio:oauth:pkce:";
    private static final String METHOD_S256 = "S256";
    private static final String METHOD_PLAIN = "plain";

    private final ScorpioOauthProperties.Pkce properties;

    public OauthPkceService(ScorpioOauthProperties.Pkce properties) {
        this.properties = properties;
    }

    public boolean enabled() {
        return properties.isEnabled();
    }

    /**
     * 授权码生成后绑定 challenge（有则存；required 且缺失则拒绝）。
     *
     * @param code 授权码
     */
    public void bindAfterCodeIssued(@Nullable String code) {
        if (!enabled() || (code == null || code.isBlank())) {
            return;
        }
        SaRequest req = SaHolder.getRequest();
        String challenge = (req.getParam("code_challenge") == null ? null : req.getParam("code_challenge").trim());
        String method = ((req.getParam("code_challenge_method") == null ? null : req.getParam("code_challenge_method").trim()) == null || (req.getParam("code_challenge_method") == null ? null : req.getParam("code_challenge_method").trim()).isBlank() ? METHOD_PLAIN : (req.getParam("code_challenge_method") == null ? null : req.getParam("code_challenge_method").trim()));
        if ((challenge == null || challenge.isBlank())) {
            if (properties.isRequired()) {
                throw new SaOAuth2Exception("缺少 code_challenge")
                        .setCode(SaOAuth2ErrorCode.CODE_30125);
            }
            return;
        }
        String normalized = method.toUpperCase(Locale.ROOT);
        if (!METHOD_S256.equals(normalized) && !METHOD_PLAIN.equalsIgnoreCase(method)) {
            throw new SaOAuth2Exception("不支持的 code_challenge_method: " + method)
                    .setCode(SaOAuth2ErrorCode.CODE_30125);
        }
        long ttl = SaOAuth2Manager.getServerConfig().getCodeTimeout();
        SaManager.getSaTokenDao().set(KEY_PREFIX + code, normalized + "|" + challenge, ttl);
    }

    /**
     * 换票前校验 code_verifier（有绑定才校验；required 时无绑定也拒绝无 verifier 的请求）。
     *
     * @param code 授权码
     */
    public void validateBeforeToken(@Nullable String code) {
        if (!enabled() || (code == null || code.isBlank())) {
            return;
        }
        String bound = SaManager.getSaTokenDao().get(KEY_PREFIX + code);
        SaRequest req = SaHolder.getRequest();
        String verifier = (req.getParam("code_verifier") == null ? null : req.getParam("code_verifier").trim());
        if ((bound == null || bound.isBlank())) {
            if (properties.isRequired() && (verifier == null || verifier.isBlank())) {
                throw new SaOAuth2Exception("缺少 code_verifier")
                        .setCode(SaOAuth2ErrorCode.CODE_30125);
            }
            return;
        }
        if ((verifier == null || verifier.isBlank())) {
            throw new SaOAuth2Exception("缺少 code_verifier")
                    .setCode(SaOAuth2ErrorCode.CODE_30125);
        }
        int sep = bound.indexOf('|');
        if (sep <= 0) {
            throw new SaOAuth2Exception("PKCE 绑定损坏")
                    .setCode(SaOAuth2ErrorCode.CODE_30125);
        }
        String method = bound.substring(0, sep);
        String challenge = bound.substring(sep + 1);
        if (!matches(method, challenge, verifier)) {
            throw new SaOAuth2Exception("无效 code_verifier")
                    .setCode(SaOAuth2ErrorCode.CODE_30125);
        }
        SaManager.getSaTokenDao().delete(KEY_PREFIX + code);
    }

    private static boolean matches(String method, String challenge, String verifier) {
        if (METHOD_S256.equals(method)) {
            try {
                byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(verifier.getBytes(StandardCharsets.US_ASCII));
                String computed = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
                String expected = challenge == null ? null : challenge.replace("=", "");
                return Objects.equals(computed, expected);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 unavailable", e);
            }
        }
        return Objects.equals(challenge, verifier);
    }
}
