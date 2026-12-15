package com.lvpb.scorpio.framework.plugin.license;

import com.lvpb.scorpio.framework.plugin.feature.CommunityFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 许可验签是纯函数。失败退回社区，不抛出让宿主起不来。
 */
class LicenseVerifierContractTest {

    @Test
    void validSignatureEnablesListedEnterpriseFeature() throws Exception {
        Keys keys = keys();
        String json = payload("inst-1");
        String envelope = LicenseVerifier.sign(json, keys.keyId(), keys.privateKey());
        LicenseDecision decision = LicenseVerifier.evaluate(json, envelope,
                Map.of(keys.keyId(), keys.publicKey()), "inst-1", Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(decision.useCommunity()).isFalse();
        FeatureGate gate = LicenseFeatureGate.fromDecision(decision);
        assertThat(gate.edition()).isEqualTo("enterprise");
        assertThat(gate.isEnabled("ee.payroll")).isTrue();
        assertThat(gate.isEnabled("ee.other")).isFalse();
        assertThat(gate.isEnabled("reports")).isTrue();
    }

    @Test
    void tamperExpiryAndUnknownFieldFallBackToCommunity() throws Exception {
        Keys keys = keys();
        String json = payload("inst-1");
        String envelope = LicenseVerifier.sign(json, keys.keyId(), keys.privateKey());
        Map<String, String> trusted = Map.of(keys.keyId(), keys.publicKey());
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        byte[] flipped = json.getBytes(StandardCharsets.UTF_8);
        flipped[0] ^= 0x01;
        LicenseDecision tampered = LicenseVerifier.evaluate(new String(flipped, StandardCharsets.UTF_8), envelope,
                trusted, "inst-1", now);
        assertThat(tampered.useCommunity()).isTrue();
        assertThat(LicenseFeatureGate.fromDecision(tampered)).isInstanceOf(CommunityFeatureGate.class);

        String unknownJson = json.substring(0, json.length() - 1) + ",\"extra\":1}";
        String unknownEnvelope = LicenseVerifier.sign(unknownJson, keys.keyId(), keys.privateKey());
        LicenseDecision unknown = LicenseVerifier.evaluate(unknownJson, unknownEnvelope, trusted, "inst-1", now);
        assertThat(unknown.useCommunity()).isTrue();

        LicenseDecision expired = LicenseVerifier.evaluate(json, envelope, trusted, "inst-1",
                Instant.parse("2100-01-01T00:00:00Z"));
        assertThat(expired.useCommunity()).isTrue();
        assertThat(LicenseVerifier.evaluate(null, envelope, trusted, "inst-1", now).useCommunity()).isTrue();
    }

    private static String payload(String installationId) {
        return "{\"keyId\":\"dev\",\"customerId\":\"acme\",\"installationId\":\"" + installationId + "\","
                + "\"pluginIds\":[\"demo\"],\"featureCodes\":[\"ee.payroll\"],"
                + "\"validUntil\":\"2099-01-01T00:00:00Z\",\"maintenanceUntil\":\"2099-01-01T00:00:00Z\"}";
    }

    private static Keys keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        KeyPair pair = generator.generateKeyPair();
        Base64.Encoder encoder = Base64.getEncoder();
        return new Keys("dev",
                encoder.encodeToString(pair.getPrivate().getEncoded()),
                encoder.encodeToString(pair.getPublic().getEncoded()));
    }

    private record Keys(String keyId, String privateKey, String publicKey) {
    }
}
