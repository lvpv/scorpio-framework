package com.lvpb.scorpio.framework.plugin.delivery;

import cn.hutool.core.util.ObjectUtil;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 包摘要（38 号 Q4/Q6——文件级 SHA-256 清单：manifest+文件摘要的签名载荷）。
 *
 * <p><b>指纹与签署的分工</b>（Q4 裁决核心）：本类生成摘要清单（指纹——
 * 检测意外损坏）；发布者对清单整体签名（签署——锚定身份防恶意篡改：
 * 攻击者能改包但伪造不了签名[无私钥]）。两者配合构成包签名通道：</p>
 *
 * <pre>
 * 发布侧：digests = PackageDigests.of(zip) → signature = Ed25519.sign(digests 文本)
 * 验证侧：digests' = of(zip') → Ed25519.verify(digests' 文本, signature)
 *         逐字节一致才通过（fail-closed——来源不可信硬边界）
 * </pre>
 *
 * @author lvpb
 */
public final class PackageDigests {

    /**
     * 摘要清单的行格式（name|sha256——逐行拼接为清单文本）。
     */
    private static final String LINE_FORMAT = "%s|%s%n";

    private PackageDigests() {
    }

    /**
     * 生成摘要清单（全部文件条目按名称排序——顺序稳定使清单文本确定）。
     *
     * @param structure ZIP 结构
     * @param bytes     包字节（内容提取的参照系）
     * @return name→sha256 映射（有序——名称字典序）
     * @throws IllegalArgumentException 任何条目提取失败（内容防线在对账期已拦截）
     */
    public static Map<String, String> of(ZipStructure structure, byte[] bytes) {
        Map<String, String> digests = new LinkedHashMap<>();
        structure.entries().stream()
                .filter(e -> !e.directory())
                .sorted(java.util.Comparator.comparing(ZipStructure.ZipEntry::name))
                .forEach(entry -> digests.put(entry.name(),
                        sha256Hex(structure.extract(bytes, entry))));
        return digests;
    }

    /**
     * 清单文本（签名载荷——name|sha256 逐行；顺序确定使同包文本一致）。
     *
     * @param digests 摘要清单
     * @return 签名载荷文本
     */
    public static String toDocument(Map<String, String> digests) {
        StringBuilder builder = new StringBuilder();
        digests.forEach((name, hash) -> builder.append(LINE_FORMAT.formatted(name, hash)));
        return builder.toString();
    }

    /**
     * 对清单文本签名（Ed25519 原语内联——信封格式 keyId|payloadB64|sigB64
     * 与 verify 对称；B-6-3 前复用 LicenseCodec.sign[同算法族]，License 迁出
     * 商业授权层后内联同形态——信封解析归 PackageSignatureVerifier）。
     *
     * @param digests         摘要清单
     * @param keyId           keyId
     * @param privateKeyBase64 Ed25519 私钥（base64 PKCS8）
     * @return 签名信封 keyId|payloadB64|signatureB64
     */
    public static String sign(Map<String, String> digests, String keyId, String privateKeyBase64) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(privateKeyBase64);
            java.security.PrivateKey privateKey = java.security.KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(keyBytes));
            byte[] payloadBytes = toDocument(digests)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            java.security.Signature signer = java.security.Signature.getInstance("Ed25519");
            signer.initSign(privateKey);
            signer.update(payloadBytes);
            return keyId + "|" + Base64.getEncoder().encodeToString(payloadBytes) + "|"
                    + Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new IllegalArgumentException("摘要清单签发失败: " + e.getMessage(), e);
        }
    }

    /**
     * 验证清单签名（包签名通道——fail-closed）。
     *
     * @param digests        待验清单（对包重新计算的）
     * @param keyId          keyId
     * @param signatureB64   签名 base64
     * @param trustedKeys    信任公钥 map（keyId→base64）
     * @return true 签名有效
     */
    public static boolean verify(Map<String, String> digests, String keyId, String signatureB64,
                                 Map<String, String> trustedKeys) {
        // 批内消化坑：LicenseCodec.verify 绑定许可语义（载荷强制解析 LicensePayload JSON）
        // ——摘要清单是纯文本载荷不兼容；改用底层 Ed25519 原语直验（同算法不复用语义层）
        try {
            String keyB64 = trustedKeys.get(keyId);
            if (ObjectUtil.isNull(keyB64)) {
                return false;
            }
            java.security.PublicKey publicKey = java.security.KeyFactory.getInstance("Ed25519")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(
                            Base64.getDecoder().decode(keyB64)));
            java.security.Signature verifier = java.security.Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update(toDocument(digests).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signatureB64));
        } catch (Exception e) {
            return false; // fail-closed：任何异常=验证失败=拒绝安装
        }
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
