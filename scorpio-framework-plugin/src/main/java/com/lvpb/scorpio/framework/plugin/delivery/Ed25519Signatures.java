package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;

/**
 * Ed25519 信封 {@code ed25519:<keyId>:<signatureBase64>}。验签按 keyId 取公钥；空信任集失败。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class Ed25519Signatures {

    private Ed25519Signatures() {
    }

    /**
     * @param payload          被签名的原文
     * @param keyId 不含冒号的 keyId
     * @param privateKeyBase64 PKCS#8 私钥 base64
     * @return 信封
     */
    public static String sign(byte[] payload, String keyId, String privateKeyBase64) {
        if (!StringUtils.hasText(keyId) || keyId.indexOf(':') >= 0) {
            throw new FrameworkException(PluginReason.PLUGIN_SIGNATURE_REJECTED, "keyId 非法");
        }
        try {
            PrivateKey privateKey = KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyBase64)));
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(privateKey);
            signer.update(payload);
            return "ed25519:" + keyId + ":" + Base64.getEncoder().encodeToString(signer.sign());
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new FrameworkException(PluginReason.PLUGIN_SIGNATURE_REJECTED, "签发失败: " + ex.getMessage(), ex);
        } catch (Exception ex) {
            throw new FrameworkException(PluginReason.PLUGIN_SIGNATURE_REJECTED, "签发失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * @param payload     被签名的原文
     * @param envelope    {@code ed25519:<keyId>:<signatureBase64>}
     * @param trustedKeys keyId → X.509 公钥 base64
     * @return 是否通过
     */
    public static boolean verify(byte[] payload, @Nullable String envelope, @Nullable Map<String, String> trustedKeys) {
        Parsed parsed = parse(envelope);
        if (Objects.isNull(parsed) || Objects.isNull(trustedKeys) || trustedKeys.isEmpty()) {
            return false;
        }
        String key = trustedKeys.get(parsed.keyId());
        if (!StringUtils.hasText(key)) {
            return false;
        }
        try {
            PublicKey publicKey = KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(key)));
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update(payload);
            return verifier.verify(parsed.signature());
        } catch (RuntimeException ex) {
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * @param envelope 信封
     * @return 解析结果；格式不对时为 null
     */
    public static @Nullable Parsed parse(@Nullable String envelope) {
        if (!StringUtils.hasText(envelope)) {
            return null;
        }
        String[] parts = envelope.split(":", 3);
        if (parts.length != 3 || !"ed25519".equals(parts[0]) || parts[1].isBlank() || parts[2].isBlank()) {
            return null;
        }
        try {
            return new Parsed(parts[1], Base64.getDecoder().decode(parts[2]));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * @param keyId     公钥 id
     * @param signature 裸签名
     */
    public record Parsed(String keyId, byte[] signature) {
    }
}
