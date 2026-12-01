package com.lvpb.scorpio.framework.crypto.spi;

import org.jspecify.annotations.Nullable;

/**
 * 租户密钥 SPI（23 号 Q1 用户追加场景——不同租户自配算法与密钥）
 *
 * <p><b>信封加密契约</b>：租户密钥在业务库中以<b>密文</b>存储（全局主密钥加密——
 * {@code CryptoKeyEnvelope}；主密钥在自举文件/环境变量永不上库），实现方返回的
 * encryptedKey 为密文形态，由框架统一解包——实现侧不需要（也不应该）接触主密钥。</p>
 *
 * <p><b>热路径契约</b>（23 号 Q8 同款）：加解密高频调用——实现方必须自缓存
 * （租户密钥低频变更，缓存命中率天然高；轮换时刷新缓存归业务）。</p>
 *
 * <p><b>可空语义</b>：null=该租户未配置独立密钥 → 框架落全局默认密钥。
 * 全局默认密钥不经本 SPI（框架从配置面/自举直接解析）。</p>
 *
 * @author lvpb
 */
public interface CryptoKeyProvider {

    /**
     * 查询租户密钥材料。
     *
     * @param tenantId 租户 ID（来自 TenantContext）
     * @return 密钥材料；null=未配置（落全局默认）
     */
    @Nullable
    CryptoKeyMaterial findByTenant(Long tenantId);

    /**
     * 租户密钥材料（Q1 裁决——租户级算法混搭自由）
     *
     * @param encryptedKey 密钥密文（信封加密形态——框架经主密钥解包；Base64）
     * @param algorithm    该租户的对称加密算法（可空——空则跟全局配置）
     * @param keyId        密钥版本标识（FPC1 轮换用——可空则框架生成租户前缀 keyId）
     */
    record CryptoKeyMaterial(
            String encryptedKey,
            @Nullable String algorithm,
            @Nullable String keyId) {
    }
}
