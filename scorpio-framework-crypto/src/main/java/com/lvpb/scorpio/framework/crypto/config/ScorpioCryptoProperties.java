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
 * <p>密钥自举：master-key/global-key 未显式配置时由 EPP 首启生成并写入
 * {@code ~/.scorpio/secrets/crypto.properties}（forge 同款能力、路径简化）。</p>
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
     * 信封主密钥（Base64 AES 16/24/32 字节——加密租户密钥；<b>永不上库</b>，
     * 仅自举文件/环境变量承载；未配置则租户密钥隔离不可用——fail-fast）
     */
    private String masterKey;

    /**
     * 全局默认对称密钥（Base64——解析链兜底：租户未配 SPI 时命中；SM4 需 16 字节，
     * AES-GCM 16/24/32 字节；未配置且租户也未配则解析链 fail-closed）
     */
    private String globalKey;

    /**
     * 全局密钥版本标识（FPC1 密文头/轮换追溯——自举时生成 bootstrap-{随机}）
     */
    private String globalKeyId = CryptoConstants.GLOBAL_KEY_ID_DEFAULT;

    /**
     * 密钥自举开关（EPP——true=master-key/global-key 未显式配置时首启生成；
     * 纯生产环境显式配密钥的可关闭）
     */
    private boolean bootstrapEnabled = true;

    /**
     * 自举文件路径（默认 ~/.scorpio/secrets/crypto.properties——多实例共享主机时
     * 各实例应显式区分路径或统一共享同一份）
     */
    private String bootstrapFile;

    /**
     * 双读策略（FPC1 双读的旧值侧——23 号 Q4）：true=非 FPC1 值按明文透传（迁移
     * 窗口期：存量明文列可读可迁）；false=遇非 FPC1 值 fail-closed 抛错（<b>默认
     * ——未迁移不裸读；canRetireLegacy 成立后的终态也是 false）
     */
    private boolean legacyReadEnabled = false;
}
