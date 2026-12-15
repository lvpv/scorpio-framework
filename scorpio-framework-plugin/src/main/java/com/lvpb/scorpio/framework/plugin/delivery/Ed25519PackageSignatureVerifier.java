package com.lvpb.scorpio.framework.plugin.delivery;

import java.util.Map;

/**
 * 用描述中的 keyId 选择信任公钥，对清单文本做 Ed25519 验签。
 */
public class Ed25519PackageSignatureVerifier implements PackageSignatureVerifier {

    @Override
    public boolean verify(ZipStructure structure, byte[] bytes, String signature, Map<String, String> trustedKeys) {
        if (signature == null || signature.isBlank() || trustedKeys == null || trustedKeys.isEmpty()) {
            return false;
        }
        if (Ed25519Signatures.parse(signature) == null) {
            return false;
        }
        try {
            Map<String, String> digests = PackageDigests.of(structure, bytes);
            return PackageDigests.verify(digests, signature, trustedKeys);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
