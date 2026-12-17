package com.lvpb.scorpio.framework.plugin.delivery;

import java.util.Map;

/**
 * 包签名验证。无签名、未知 keyId、验签失败都拒绝。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface PackageSignatureVerifier {

    /**
     * @param structure   ZIP 结构
     * @param bytes       包字节
     * @param signature   {@code ed25519:<keyId>:<signatureBase64>}
     * @param trustedKeys keyId → X.509 公钥 base64
     * @return 是否通过
     */
    boolean verify(ZipStructure structure, byte[] bytes, String signature, Map<String, String> trustedKeys);

    PackageSignatureVerifier ED25519 = new Ed25519PackageSignatureVerifier();
}
