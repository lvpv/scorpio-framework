package com.lvpb.scorpio.framework.crypto.config;

import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import com.lvpb.scorpio.framework.crypto.enums.AsymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * crypto 模块配置面（23 号 Q1 裁决——按用途独立配置、任意混搭，无"栈"抽象层）
 *
 * <p>三项算法各配各的（SM4+RSA+SM3 混搭完全合法），默认 SM4/SM2/SM3（电信
 * 国密主场景）。租户级覆盖经 {@code CryptoKeyProvider} SPI 材料（Q1 用户追加场景：
 * 不同租户自配算法与密钥），本配置面为全局默认。</p>
 *
 * <p><b>约定</b>：不自动生成密钥。使用方须显式配置 {@code master-key} /
 * {@code global-key}（环境变量、密钥管理或 {@code spring.config.import} 导入已有文件）。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.crypto")
public class ScorpioCryptoProperties {

    /**
     * 模块总开关（false=装配类整体不生效）
     */
    private boolean enabled = true;

    /**
     * 对称算法（默认 SM4；可配 AES_GCM——国际栈）
     */
    private String symmetricAlgorithm = SymmetricAlgorithm.SM4.code();

    /**
     * 非对称算法（默认 SM2；可配 RSA——国际栈；密钥协商 Q5 将来消费）
     */
    private String asymmetricAlgorithm = AsymmetricAlgorithm.SM2.code();

    /**
     * 散列算法（默认 SM3；可配 SHA256——国际栈）
     */
    private String hashAlgorithm = HashAlgorithm.SM3.code();

    /**
     * 信封主密钥（Base64 AES 16/24/32 字节——加密租户密钥；<b>永不上库</b>；
     * 未配置则租户密钥隔离不可用）
     */
    private String masterKey;

    /**
     * 全局默认对称密钥（Base64——解析链兜底：租户未配 SPI 时命中；SM4 需 16 字节，
     * AES-GCM 16/24/32 字节；未配置且租户也未配则解析链 fail-closed）
     */
    private String globalKey;

    /**
     * 全局密钥版本标识（FPC1 密文头/轮换追溯）
     */
    private String globalKeyId = CryptoConstants.GLOBAL_KEY_ID_DEFAULT;

}
