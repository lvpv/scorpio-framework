package com.lvpb.scorpio.framework.crypto.spi;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import java.util.Base64;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.core.AesGcmEncryptor;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;

import java.util.Arrays;
import java.util.Objects;

/**
 * 信封加密器（全局主密钥加密/解包租户密钥）
 *
 * <p><b>职责</b>：租户密钥经全局主密钥（须显式配置 scorpio.crypto.master-key）
 * 加解密。<b>框架持有主密钥</b>（实现方不接触）；{@code CryptoKeyProvider} 实现方只
 * 返回密文——主密钥永不上库、不进业务库。</p>
 *
 * <p>主密钥用 AES-GCM 加密租户密钥（每租户密钥的加密 IV 独立随机——
 * 密文形态 Base64(iv ‖ cipher)）。</p>
 *
 * <p><b>主密钥为空时 {@link #isReady()} false</b>——租户隔离特性不可用：
 * 未命中租户材料时静默落全局兜底（正常业务态），但<b>真要用信封（seal/unseal）
 * 即 fail-fast 拒绝</b>，不静默降级（加密体系红线）。</p>
 *
 * <p>线程安全：主密钥与加密器实例构造后不可变，方法无状态可并发调用。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class CryptoKeyEnvelope {

    /**
     * 合法主密钥长度档（AES-128/192/256）
     */
    private static final int[] MASTER_KEY_LENGTHS = {16, 24, 32};

    /**
     * 主密钥字节（空则信封不可用）
     */
    private final byte[] masterKey;
    /**
     * 主密钥 Base64 形态（算法层入参缓存——免每次编码）
     */
    private final String base64MasterKey;
    /**
     * 信封加密器实例（无状态可复用）
     */
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor();

    /**
     * 构造注入。
     *
     * @param base64MasterKey 主密钥 Base64（16/24/32 字节 AES 密钥；空则信封不可用）
     */
    public CryptoKeyEnvelope(String base64MasterKey) {
        if (!CryptoStrings.isBlank(base64MasterKey)) {
            byte[] decoded = Base64.getDecoder().decode(base64MasterKey);
            if (Arrays.stream(MASTER_KEY_LENGTHS).noneMatch(length -> decoded.length == length)) {
                throw new IllegalArgumentException(
                        "信封主密钥必须 16/24/32 字节 AES 密钥（当前 " + decoded.length + " 字节）");
            }
            this.masterKey = decoded;
            this.base64MasterKey = base64MasterKey;
        } else {
            this.masterKey = null;
            this.base64MasterKey = null;
        }
    }

    /**
     * 信封是否就绪（主密钥已配置）。
     *
     * @return true 就绪；false=租户密钥隔离不可用（未配置主密钥）
     */
    public boolean isReady() {
        return Objects.nonNull(masterKey);
    }

    /**
     * 用主密钥加密租户密钥（管理侧生成材料用——返回值即业务库存储形态）。
     *
     * @param plainKey 租户密钥明文（Base64）
     * @return 密文（Base64(iv ‖ cipher)——存业务库形态）
     */
    public String seal(String plainKey) {
        requireReady();
        return encryptor.encrypt(plainKey, base64MasterKey);
    }

    /**
     * 解包租户密钥密文（热路径——TenantKeySource 已按 sealedKey 缓存去重）。
     *
     * @param sealedKey 信封密文（Base64(iv ‖ cipher)）
     * @return 租户密钥明文（Base64）
     */
    public String unseal(String sealedKey) {
        requireReady();
        try {
            return encryptor.decrypt(sealedKey, base64MasterKey);
        } catch (IllegalStateException e) {
            // 密文损坏或主密钥不匹配（轮换后旧密文）——治理问题须暴露，不吞
            throw new FrameworkException(CryptoReason.UNSEAL_FAILED, e.getMessage(), e);
        }
    }

    /**
     * 就绪校验（未配置主密钥 fail-fast——不静默降级）
     */
    private void requireReady() {
        if (Objects.isNull(masterKey)) {
            throw new FrameworkException(CryptoReason.MASTER_KEY_REQUIRED);
        }
    }
}