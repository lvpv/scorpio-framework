package com.lvpb.scorpio.framework.core.contract;

/**
 * 文本加密器契约（Q-F1-16：接口上收到 core，实现位于 crypto 模块）
 *
 * <p>上收目的：防 mybatis ↔ crypto 反向依赖（R1-13）——mybatis 字段加密
 * 依赖本接口而非 crypto 模块本身，方向永远指向 core。</p>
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
