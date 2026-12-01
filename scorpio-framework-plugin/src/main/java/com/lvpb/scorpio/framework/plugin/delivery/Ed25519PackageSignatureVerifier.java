package com.lvpb.scorpio.framework.plugin.delivery;

import cn.hutool.core.util.ObjectUtil;
import java.util.Map;

/**
 * Ed25519 包签名验证器（38 号 Q4——缺省实现，fail-closed）。
 *
 * <p><b>验证链</b>：ZIP 内容重算摘要清单 → 与发布侧签署的清单文本比对
 * （经 Ed25519 验签锚定发布者身份）。任何环节失败（提取失败/验签失败/
 * keyring 无 keyId）= false = 拒绝安装。</p>
 *
 * @author lvpb
 */
public class Ed25519PackageSignatureVerifier implements PackageSignatureVerifier {

    /**
     * 签名串的算法前缀（描述文件 signature 字段——"ed25519:" 前缀的 base64）
     */
    private static final String PREFIX = "ed25519:";

    @Override
    public boolean verify(ZipStructure structure, byte[] bytes, String signature,
                         Map<String, String> trustedKeys) {
        if (ObjectUtil.isNull(signature) || signature.isBlank() || ObjectUtil.isNull(trustedKeys) || trustedKeys.isEmpty()) {
            return false; // 无签名/无 keyring = fail-closed
        }
        String signatureBody = signature.startsWith(PREFIX)
                ? signature.substring(PREFIX.length()) : signature;
        try {
            // keyId 取信任键的稳定选择（描述 publisher 域归扩展——首期用唯一 key 的 keyId；
            // 多发布者 keyring 场景：keyId 进描述文件的扩展字段，登记记录项）
            String keyId = trustedKeys.keySet().iterator().next();
            Map<String, String> digests = PackageDigests.of(structure, bytes);
            return PackageDigests.verify(digests, keyId, signatureBody, trustedKeys);
        } catch (Exception e) {
            return false; // 任何异常 = 验证失败（fail-closed 不降级）
        }
    }
}
