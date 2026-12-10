package com.lvpb.scorpio.framework.oauth.pkce;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.error.SaOAuth2ErrorCode;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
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
        if (!enabled() || StrUtil.isBlank(code)) {
            return;
        }
        SaRequest req = SaHolder.getRequest();
        String challenge = StrUtil.trim(req.getParam("code_challenge"));
        String method = StrUtil.blankToDefault(StrUtil.trim(req.getParam("code_challenge_method")), METHOD_PLAIN);
        if (StrUtil.isBlank(challenge)) {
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
        if (!enabled() || StrUtil.isBlank(code)) {
            return;
        }
        String bound = SaManager.getSaTokenDao().get(KEY_PREFIX + code);
        SaRequest req = SaHolder.getRequest();
        String verifier = StrUtil.trim(req.getParam("code_verifier"));
        if (StrUtil.isBlank(bound)) {
            if (properties.isRequired() && StrUtil.isBlank(verifier)) {
                throw new SaOAuth2Exception("缺少 code_verifier")
                        .setCode(SaOAuth2ErrorCode.CODE_30125);
            }
            return;
        }
        if (StrUtil.isBlank(verifier)) {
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
            byte[] digest = DigestUtil.sha256(verifier.getBytes(StandardCharsets.US_ASCII));
            String computed = Base64.encodeUrlSafe(digest);
            // 去填充，与常见客户端一致
            computed = StrUtil.removeSuffix(computed, "=");
            String expected = StrUtil.removeSuffix(challenge, "=");
            return StrUtil.equals(computed, expected);
        }
        return StrUtil.equals(challenge, verifier);
    }
}
