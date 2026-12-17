package com.lvpb.scorpio.framework.core.contract;

/**
 * 文本加解密契约。实现由 crypto 模块提供。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface TextEncryptor {

    /**
     * 加密明文。
     *
     * @param plainText 明文
     * @return 密文
     */
    String encrypt(String plainText);

    /**
     * 解密密文。
     *
     * @param cipherText 密文
     * @return 明文
     */
    String decrypt(String cipherText);

    /**
     * 当前生效密钥标识（轮换追溯用）。
     *
     * @return 密钥 ID
     */
    String currentKeyId();
}
