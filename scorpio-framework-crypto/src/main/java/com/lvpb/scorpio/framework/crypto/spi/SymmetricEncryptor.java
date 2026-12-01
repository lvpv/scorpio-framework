package com.lvpb.scorpio.framework.crypto.spi;

import org.jspecify.annotations.Nullable;

/**
 * 对称加密 SPI（23 号规格——算法层契约，混搭配置的执行面）
 *
 * <p>实现经 EncryptorFactory 注册制收集（业务可扩自定义算法——同
 * DataScopePredicateProvider 注册模式）；密文 Base64 传递。</p>
 *
 * <p><b>密钥可空语义</b>：null/空时由工厂按解析链定密钥（租户 SPI → 全局配置）——
 * 实现层不做密钥兜底（单一密钥职责归解析链）。</p>
 *
 * @author lvpb
 */
public interface SymmetricEncryptor {

    /**
     * 本实现支持的算法。
     *
     * @return 算法
     */
    com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm algorithm();

    /**
     * 加密（指定密钥——Base64）。
     *
     * @param plainText 明文
     * @param base64Key 密钥（可空——空则抛 IllegalState 由调用方先解析）
     * @return 密文 Base64
     */
    String encrypt(String plainText, String base64Key);

    /**
     * 解密（指定密钥——Base64）。
     *
     * @param cipherText 密文 Base64
     * @param base64Key  密钥（可空同上）
     * @return 明文
     */
    String decrypt(String cipherText, @Nullable String base64Key);
}
