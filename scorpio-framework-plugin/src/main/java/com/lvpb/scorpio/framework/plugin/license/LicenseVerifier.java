package com.lvpb.scorpio.framework.plugin.license;

import com.lvpb.scorpio.framework.plugin.delivery.Ed25519Signatures;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * 离线许可验签。无文件、无表。验签失败、过期或无载荷时返回社区结果。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class LicenseVerifier {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private LicenseVerifier() {
    }

    /**
     * 对载荷 JSON 原文签名。验签方必须使用同一段 UTF-8。
     *
     * @param payloadJson      载荷 JSON
     * @param keyId            公钥 id
     * @param privateKeyBase64 PKCS#8 私钥
     * @return 信封
     */
    public static String sign(String payloadJson, String keyId, String privateKeyBase64) {
        return Ed25519Signatures.sign(payloadJson.getBytes(StandardCharsets.UTF_8), keyId, privateKeyBase64);
    }

    /**
     * @param payloadJson            载荷 JSON 原文；空则社区
     * @param signature              信封
     * @param trustedKeys            信任公钥
     * @param expectedInstallationId 调用方期望的安装标识；空则不比对
     * @param now                    判定时刻
     * @return 许可或社区
     */
    public static LicenseDecision evaluate(@Nullable String payloadJson, @Nullable String signature,
                                           @Nullable Map<String, String> trustedKeys,
                                           @Nullable String expectedInstallationId, @Nullable Instant now) {
        try {
            if (!StringUtils.hasText(payloadJson)) {
                return LicenseDecision.community("无载荷");
            }
            if (Objects.isNull(now)) {
                return LicenseDecision.community("缺少判定时间");
            }
            if (!Ed25519Signatures.verify(payloadJson.getBytes(StandardCharsets.UTF_8), signature, trustedKeys)) {
                return LicenseDecision.community("验签失败");
            }
            LicensePayload payload = MAPPER.readValue(payloadJson, LicensePayload.class);
            if (Objects.isNull(payload) || !StringUtils.hasText(payload.validUntil())) {
                return LicenseDecision.community("无载荷");
            }
            if (StringUtils.hasText(expectedInstallationId)
                    && !expectedInstallationId.equals(payload.installationId())) {
                return LicenseDecision.community("installationId 不符");
            }
            Instant until = Instant.parse(payload.validUntil());
            if (now.isAfter(until)) {
                return LicenseDecision.community("许可过期");
            }
            return LicenseDecision.licensed(payload);
        } catch (RuntimeException ex) {
            return LicenseDecision.community("许可不可用");
        }
    }
}
