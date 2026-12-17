package com.lvpb.scorpio.framework.plugin.delivery;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 包摘要。清单是按路径排序的 {@code name|sha256} 行，签名覆盖该文本的 UTF-8。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PackageDigests {

    private PackageDigests() {
    }

    /**
     * @param structure ZIP 结构
     * @param bytes     包字节
     * @return 路径 → sha256
     */
    public static Map<String, String> of(ZipStructure structure, byte[] bytes) {
        Map<String, String> digests = new LinkedHashMap<>();
        structure.entries().stream()
                .filter(entry -> !entry.directory())
                .sorted(Comparator.comparing(ZipStructure.ZipEntry::name))
                .forEach(entry -> {
                    byte[] content = DescriptorCanonical.forDigest(entry.name(), structure.extract(bytes, entry));
                    digests.put(entry.name(), sha256Hex(content));
                });
        return digests;
    }

    /**
     * @param digests 摘要
     * @return 清单文本
     */
    public static String toDocument(Map<String, String> digests) {
        StringBuilder builder = new StringBuilder();
        digests.forEach((name, hash) -> builder.append(name).append('|').append(hash).append('\n'));
        return builder.toString();
    }

    /**
     * @param digests          摘要
     * @param keyId            公钥 id
     * @param privateKeyBase64 PKCS#8 私钥
     * @return {@code ed25519:<keyId>:<signatureBase64>}
     */
    public static String sign(Map<String, String> digests, String keyId, String privateKeyBase64) {
        byte[] payload = toDocument(digests).getBytes(StandardCharsets.UTF_8);
        return Ed25519Signatures.sign(payload, keyId, privateKeyBase64);
    }

    /**
     * @param digests     待验摘要
     * @param envelope    描述里的 signature
     * @param trustedKeys 信任公钥
     * @return 是否通过
     */
    public static boolean verify(Map<String, String> digests, String envelope, Map<String, String> trustedKeys) {
        byte[] payload = toDocument(digests).getBytes(StandardCharsets.UTF_8);
        return Ed25519Signatures.verify(payload, envelope, trustedKeys);
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new FrameworkException(PluginReason.PLUGIN_PACKAGE_INVALID, "SHA-256 不可用", ex);
        }
    }
}
