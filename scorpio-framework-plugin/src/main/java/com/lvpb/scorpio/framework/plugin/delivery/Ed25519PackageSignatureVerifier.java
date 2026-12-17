package com.lvpb.scorpio.framework.plugin.delivery;

import java.util.Map;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 用描述中的 keyId 选择信任公钥，对清单文本做 Ed25519 验签。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class Ed25519PackageSignatureVerifier implements PackageSignatureVerifier {

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param structure 结构
     * @param bytes 字节
     * @param signature 签名
     * @param trustedKeys 受信任键
     * @return 是否成立
     */
    @Override
    public boolean verify(ZipStructure structure, byte[] bytes, String signature, Map<String, String> trustedKeys) {
        if (!StringUtils.hasText(signature) || Objects.isNull(trustedKeys) || trustedKeys.isEmpty()) {
            return false;
        }
        if (Objects.isNull(Ed25519Signatures.parse(signature))) {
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
