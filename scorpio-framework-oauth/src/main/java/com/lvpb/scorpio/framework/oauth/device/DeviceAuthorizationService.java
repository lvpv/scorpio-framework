package com.lvpb.scorpio.framework.oauth.device;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * RFC 8628 Device Authorization：发码、用户确认、轮询状态。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DeviceAuthorizationService {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_APPROVED = "approved";
    public static final String STATUS_DENIED = "denied";

    private static final String DEVICE_KEY = "scorpio:oauth:device:";
    private static final String USER_KEY = "scorpio:oauth:device:user:";

    private final ScorpioOauthProperties.Device properties;
    private final Supplier<String> issuerSupplier;

    public DeviceAuthorizationService(
            ScorpioOauthProperties.Device properties, Supplier<String> issuerSupplier) {
        this.properties = properties;
        this.issuerSupplier = issuerSupplier;
    }

    public boolean enabled() {
        return properties.isEnabled();
    }

    /**
     * 设备端申请 device_code / user_code。
     */
    public Map<String, Object> issue(String clientId, @Nullable List<String> scopes) {
        String deviceCode = IdUtil.fastSimpleUUID();
        String userCode = randomUserCode();
        long now = System.currentTimeMillis();
        long expiresIn = properties.getCodeTimeout();
        JSONObject payload = new JSONObject();
        payload.set("deviceCode", deviceCode);
        payload.set("userCode", userCode);
        payload.set("clientId", clientId);
        payload.set("scopes", scopes == null ? List.of() : scopes);
        payload.set("status", STATUS_PENDING);
        payload.set("loginId", null);
        payload.set("createdAt", now);
        payload.set("interval", properties.getInterval());
        SaManager.getSaTokenDao().set(DEVICE_KEY + deviceCode, payload.toString(), expiresIn);
        SaManager.getSaTokenDao().set(USER_KEY + userCode, deviceCode, expiresIn);

        String verificationUri = resolveVerificationUri();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("device_code", deviceCode);
        body.put("user_code", userCode);
        body.put("verification_uri", verificationUri);
        body.put("verification_uri_complete", verificationUri + "?user_code=" + userCode);
        body.put("expires_in", expiresIn);
        body.put("interval", properties.getInterval());
        return body;
    }

    /**
     * 已登录用户确认或拒绝。
     *
     * @param approve true=同意
     */
    public void decide(String userCode, Object loginId, boolean approve) {
        String normalized = normalizeUserCode(userCode);
        String deviceCode = SaManager.getSaTokenDao().get(USER_KEY + normalized);
        if (StrUtil.isBlank(deviceCode)) {
            throw new SaOAuth2Exception("无效或过期的 user_code");
        }
        JSONObject payload = loadDevice(deviceCode);
        if (payload == null) {
            throw new SaOAuth2Exception("无效或过期的 device_code");
        }
        if (!STATUS_PENDING.equals(payload.getStr("status"))) {
            throw new SaOAuth2Exception("该 user_code 已处理");
        }
        payload.set("status", approve ? STATUS_APPROVED : STATUS_DENIED);
        payload.set("loginId", String.valueOf(loginId));
        long ttl = remainingTtl(payload);
        SaManager.getSaTokenDao().set(DEVICE_KEY + deviceCode, payload.toString(), ttl);
    }

    /**
     * 轮询状态；approved 时返回 payload 供签发，并消费掉 device_code。
     */
    public JSONObject poll(String deviceCode, String clientId) {
        JSONObject payload = loadDevice(deviceCode);
        if (payload == null) {
            throw new SaOAuth2Exception("expired_token");
        }
        if (!StrUtil.equals(clientId, payload.getStr("clientId"))) {
            throw new SaOAuth2Exception("无效 client_id");
        }
        String status = payload.getStr("status");
        if (STATUS_PENDING.equals(status)) {
            throw new SaOAuth2Exception("authorization_pending");
        }
        if (STATUS_DENIED.equals(status)) {
            consume(deviceCode, payload.getStr("userCode"));
            throw new SaOAuth2Exception("access_denied");
        }
        if (STATUS_APPROVED.equals(status)) {
            consume(deviceCode, payload.getStr("userCode"));
            return payload;
        }
        throw new SaOAuth2Exception("invalid_grant");
    }

    private void consume(String deviceCode, @Nullable String userCode) {
        SaManager.getSaTokenDao().delete(DEVICE_KEY + deviceCode);
        if (StrUtil.isNotBlank(userCode)) {
            SaManager.getSaTokenDao().delete(USER_KEY + normalizeUserCode(userCode));
        }
    }

    private @Nullable JSONObject loadDevice(String deviceCode) {
        String raw = SaManager.getSaTokenDao().get(DEVICE_KEY + deviceCode);
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        return JSONUtil.parseObj(raw);
    }

    private long remainingTtl(JSONObject payload) {
        long created = payload.getLong("createdAt", System.currentTimeMillis());
        long elapsed = Math.max(0L, (System.currentTimeMillis() - created) / 1000L);
        return Math.max(1L, properties.getCodeTimeout() - elapsed);
    }

    private String resolveVerificationUri() {
        if (StrUtil.isNotBlank(properties.getVerificationUri())) {
            return StrUtil.removeSuffix(properties.getVerificationUri().trim(), "/");
        }
        String issuer = StrUtil.removeSuffix(StrUtil.blankToDefault(issuerSupplier.get(), ""), "/");
        return issuer + "/oauth2/device";
    }

    private static String randomUserCode() {
        final String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(9);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    private static String normalizeUserCode(String userCode) {
        return StrUtil.trim(userCode).toUpperCase(Locale.ROOT);
    }
}
