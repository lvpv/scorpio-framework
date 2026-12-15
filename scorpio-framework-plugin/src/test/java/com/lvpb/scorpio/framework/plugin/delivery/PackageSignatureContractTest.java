package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 包签名与许可签名共用 Ed25519 信封。sign 的结果必须能被 verify 接受。
 */
class PackageSignatureContractTest {

    @Test
    void signAndVerifyAreInverse() throws Exception {
        Keys keys = keys();
        byte[] payload = "plugin-bytes".getBytes(StandardCharsets.UTF_8);
        String envelope = Ed25519Signatures.sign(payload, keys.keyId(), keys.privateKey());
        Map<String, String> trusted = Map.of(keys.keyId(), keys.publicKey());

        assertThat(envelope).startsWith("ed25519:" + keys.keyId() + ":");
        assertThat(Ed25519Signatures.verify(payload, envelope, trusted)).isTrue();

        byte[] flipped = payload.clone();
        flipped[0] ^= 0x01;
        assertThat(Ed25519Signatures.verify(flipped, envelope, trusted)).isFalse();
        assertThat(Ed25519Signatures.verify(payload, envelope, Map.of("other", keys.publicKey()))).isFalse();
        assertThat(Ed25519Signatures.verify(payload, envelope, Map.of())).isFalse();
        assertThat(Ed25519Signatures.verify(payload, envelope, null)).isFalse();
    }

    @Test
    void packageSignAndVerifyStayInverseAfterSignatureIsWrittenBack() throws Exception {
        Keys keys = keys();
        String json = "{\"id\":\"demo\",\"name\":\"Demo\",\"version\":\"1.0.0\",\"edition\":\"community\","
                + "\"requiresCore\":\">=1.0.0\",\"runtime\":\"IN_PROCESS\",\"publisher\":\"scorpio\"}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(PluginConstants.DESCRIPTOR_PATH, json.getBytes(StandardCharsets.UTF_8));
        entries.put("readme.txt", "hello".getBytes(StandardCharsets.UTF_8));
        byte[] unsigned = zip(entries);
        ScorpioPluginProperties.PackageLimits limits = new ScorpioPluginProperties.PackageLimits();
        String envelope = PackageDigests.sign(PackageDigests.of(PluginZipReader.read(unsigned, limits), unsigned),
                keys.keyId(), keys.privateKey());

        String signedJson = json.substring(0, json.length() - 1) + ",\"signature\":\"" + envelope + "\"}";
        entries.put(PluginConstants.DESCRIPTOR_PATH, signedJson.getBytes(StandardCharsets.UTF_8));
        byte[] signed = zip(entries);
        ZipStructure structure = PluginZipReader.read(signed, limits);
        Map<String, String> trusted = Map.of(keys.keyId(), keys.publicKey());

        assertThat(PackageSignatureVerifier.ED25519.verify(structure, signed, envelope, trusted)).isTrue();

        entries.put("readme.txt", "hellp".getBytes(StandardCharsets.UTF_8));
        byte[] tampered = zip(entries);
        ZipStructure tamperedStructure = PluginZipReader.read(tampered, limits);
        assertThat(PackageSignatureVerifier.ED25519.verify(tamperedStructure, tampered, envelope, trusted)).isFalse();
        assertThat(PackageSignatureVerifier.ED25519.verify(structure, signed, envelope, Map.of())).isFalse();
        assertThat(PackageSignatureVerifier.ED25519.verify(structure, signed, null, trusted)).isFalse();
    }

    private static Keys keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        KeyPair pair = generator.generateKeyPair();
        Base64.Encoder encoder = Base64.getEncoder();
        return new Keys("dev",
                encoder.encodeToString(pair.getPrivate().getEncoded()),
                encoder.encodeToString(pair.getPublic().getEncoded()));
    }

    private static byte[] zip(Map<String, byte[]> entries) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private record Keys(String keyId, String privateKey, String publicKey) {
    }
}
