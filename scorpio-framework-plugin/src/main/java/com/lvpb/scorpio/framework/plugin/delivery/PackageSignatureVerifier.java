package com.lvpb.scorpio.framework.plugin.delivery;

import java.util.Map;

/**
 * 包签名验证 SPI（38 号 Q4——fail-closed：来源不可信是安全硬边界）。
 *
 * <p><b>契约</b>：实现方对「manifest+文件摘要清单」的发布者签名做验证
 * ——未通过（无签名/keyring 无对应公钥/验签失败）时拒绝安装，不存在
 * 降级安装。<b>与许可证的 fail 方向相反</b>（许可过期是商业事件降级
 * 社区版；签名失败是安全事件拒绝执行）。</p>
 *
 * <p>缺省实现 {@link Ed25519PackageSignatureVerifier}（JDK 内建——
 * 复用 LicenseCodec 的 Ed25519 算法族）。</p>
 *
 * @author lvpb
 */
public interface PackageSignatureVerifier {

    /**
     * 验证包签名。
     *
     * @param structure   ZIP 结构（manifest 可从中提取）
     * @param bytes       包字节
     * @param signature   描述文件的 signature 字段（ed25519: 前缀或 base64）
     * @param trustedKeys 信任公钥 map（keyId→base64——配置注入的 keyring）
     * @return true 验证通过（可安装）
     */
    boolean verify(ZipStructure structure, byte[] bytes, String signature,
                   Map<String, String> trustedKeys);

    /**
     * Ed25519 缺省实现（复用 LicenseCodec 算法族——摘要清单签署/验证）。
     */
    Ed25519PackageSignatureVerifier ED25519 = new Ed25519PackageSignatureVerifier();
}
