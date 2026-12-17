package com.lvpb.scorpio.framework.oauth.device;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * RFC 8628 Device Authorization：发码、用户确认、轮询状态。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DeviceAuthorizationService {

    /** 固定取值 {@code pending}。 */
    public static final String STATUS_PENDING = "pending";
    /** 固定取值 {@code approved}。 */
    public static final String STATUS_APPROVED = "approved";
    /** 固定取值 {@code denied}。 */
    public static final String STATUS_DENIED = "denied";

    private static final String DEVICE_KEY = "scorpio:oauth:device:";
    private static final String USER_KEY = "scorpio:oauth:device:user:";

    private final ScorpioOauthProperties.Device properties;
    private final Supplier<String> issuerSupplier;

    /**
     * 创建实例。
     *
     * @param properties 配置
     * @param issuerSupplier 签发者供应器
     */
    public DeviceAuthorizationService(
            ScorpioOauthProperties.Device properties, Supplier<String> issuerSupplier) {
        this.properties = properties;
        this.issuerSupplier = issuerSupplier;
    }

    /**
     * 是否打开该能力。
     *
     * @return 是否成立
     */
    public boolean enabled() {
        return properties.isEnabled();
    }

    /**
     * 设备端申请 device_code / user_code。
     *
     * @param clientId 客户端标识
     * @param scopes 范围
     * @return 键值结果
     */
    public Map<String, Object> issue(String clientId, @Nullable List<String> scopes) {
        String deviceCode = UUID.randomUUID().toString().replace("-", "");
        String userCode = randomUserCode();
        long now = System.currentTimeMillis();
        long expiresIn = properties.getCodeTimeout();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", deviceCode);
        payload.put("userCode", userCode);
        payload.put("clientId", clientId);
        payload.put("scopes", Objects.isNull(scopes) ? List.of() : scopes);
        payload.put("status", STATUS_PENDING);
        payload.put("loginId", null);
        payload.put("createdAt", now);
        payload.put("interval", properties.getInterval());
        SaManager.getSaTokenDao().set(DEVICE_KEY + deviceCode, JsonUtils.toJson(payload), expiresIn);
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
     *
     * @param userCode 用户编码
     * @param loginId 登录标识
     */
    public void decide(String userCode, Object loginId, boolean approve) {
        String normalized = normalizeUserCode(userCode);
        String deviceCode = SaManager.getSaTokenDao().get(USER_KEY + normalized);
        if (!StringUtils.hasText(deviceCode)) {
            throw new SaOAuth2Exception("无效或过期的 user_code");
        }
        Map<String, Object> payload = loadDevice(deviceCode);
        if (Objects.isNull(payload)) {
            throw new SaOAuth2Exception("无效或过期的 device_code");
        }
        if (!STATUS_PENDING.equals(stringOf(payload.get("status")))) {
            throw new SaOAuth2Exception("该 user_code 已处理");
        }
        payload.put("status", approve ? STATUS_APPROVED : STATUS_DENIED);
        payload.put("loginId", String.valueOf(loginId));
        long ttl = remainingTtl(payload);
        SaManager.getSaTokenDao().set(DEVICE_KEY + deviceCode, JsonUtils.toJson(payload), ttl);
    }

    /**
     * 轮询状态；approved 时返回 payload 供签发，并消费掉 device_code。
     *
     * @param deviceCode 设备编码
     * @param clientId 客户端标识
     * @return 键值结果
     */
    public Map<String, Object> poll(String deviceCode, String clientId) {
        Map<String, Object> payload = loadDevice(deviceCode);
        if (Objects.isNull(payload)) {
            throw new SaOAuth2Exception("expired_token");
        }
        if (!java.util.Objects.equals(clientId, stringOf(payload.get("clientId")))) {
            throw new SaOAuth2Exception("无效 client_id");
        }
        String status = stringOf(payload.get("status"));
        if (STATUS_PENDING.equals(status)) {
            throw new SaOAuth2Exception("authorization_pending");
        }
        if (STATUS_DENIED.equals(status)) {
            consume(deviceCode, stringOf(payload.get("userCode")));
            throw new SaOAuth2Exception("access_denied");
        }
        if (STATUS_APPROVED.equals(status)) {
            consume(deviceCode, stringOf(payload.get("userCode")));
            return payload;
        }
        throw new SaOAuth2Exception("invalid_grant");
    }

    private void consume(String deviceCode, @Nullable String userCode) {
        SaManager.getSaTokenDao().delete(DEVICE_KEY + deviceCode);
        if (StringUtils.hasText(userCode)) {
            SaManager.getSaTokenDao().delete(USER_KEY + normalizeUserCode(userCode));
        }
    }

    private @Nullable Map<String, Object> loadDevice(String deviceCode) {
        String raw = SaManager.getSaTokenDao().get(DEVICE_KEY + deviceCode);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return JsonUtils.toMap(raw);
    }

    private long remainingTtl(Map<String, Object> payload) {
        long created = longOf(payload.get("createdAt"), System.currentTimeMillis());
        long elapsed = Math.max(0L, (System.currentTimeMillis() - created) / 1000L);
        return Math.max(1L, properties.getCodeTimeout() - elapsed);
    }

    private String resolveVerificationUri() {
        String configured = properties.getVerificationUri();
        if (StringUtils.hasText(configured)) {
            return stripTrailingSlash(configured.trim());
        }
        String issuer = issuerSupplier.get();
        return stripTrailingSlash(!StringUtils.hasText(issuer) ? "" : issuer) + "/oauth2/device";
    }

    private static String stripTrailingSlash(String value) {
        if (value.endsWith("/")) {
            return value.substring(0, value.length() - 1);
        }
        return value;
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
        return Objects.isNull(userCode) ? "" : userCode.trim().toUpperCase(Locale.ROOT);
    }

    private static @Nullable String stringOf(@Nullable Object value) {
        return Objects.isNull(value) ? null : String.valueOf(value);
    }

    private static long longOf(@Nullable Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (Objects.nonNull(value)) {
            try {
                return Long.parseLong(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
