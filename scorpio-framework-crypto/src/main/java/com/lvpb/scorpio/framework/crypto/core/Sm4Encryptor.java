package com.lvpb.scorpio.framework.crypto.core;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import java.util.Base64;

import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.SymmetricEncryptor;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * 国密 SM4 加密器（23 号规格——CBC + 随机 IV 规避 forge 坑②）
 *
 * <p><b>密文结构</b>：Base64(iv ‖ cipherText)——随机 IV 前置拼接（解密时前 16 字节拆 IV）。
 * 修复 forge SmUtil.sm4() 默认 ECB 的同明文同密文问题。</p>
 *
 * @author lvpb
 */
public class Sm4Encryptor implements SymmetricEncryptor {

    /**
     * CBC IV 字节长度（SM4 分组 16 字节）
     */
    private static final int IV_LENGTH = 16;
    /**
     * 加密变换（CBC + PKCS5——显式 IV，规避 forge 坑② ECB 同明文同密文）
     */
    private static final String TRANSFORMATION = "SM4/CBC/PKCS5Padding";

    /**
     * 算法码。
     * @return SM4
     */
    @Override
    public SymmetricAlgorithm algorithm() {
        return SymmetricAlgorithm.SM4;
    }

    /**
     * SM4 加密（每次独立随机 IV——Base64(iv‖cipher) 输出）。
     * @param plainText 明文
     * @param base64Key 16 字节密钥（Base64）
     * @return 密文（Base64(iv‖cipher)）
     */
    @Override
    public String encrypt(String plainText, @Nullable String base64Key) {
        byte[] key = requireKey(base64Key);
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        cn.hutool.crypto.symmetric.SymmetricCrypto crypto =
                new cn.hutool.crypto.symmetric.SymmetricCrypto(TRANSFORMATION, key).setIv(iv);
        try {
            byte[] cipher = crypto.encrypt(plainText.getBytes(StandardCharsets.UTF_8));
            // iv ‖ cipher 拼接输出
            byte[] out = new byte[IV_LENGTH + cipher.length];
            System.arraycopy(iv, 0, out, 0, IV_LENGTH);
            System.arraycopy(cipher, 0, out, IV_LENGTH, cipher.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (cn.hutool.crypto.CryptoException e) {
            throw new IllegalStateException("SM4 加密失败", e);
        }
    }

    /**
     * SM4 解密（异常包装 IllegalStateException——对齐 AES-GCM 姿势供上层统一捕获）。
     * @param cipherText 密文（Base64(iv‖cipher)）
     * @param base64Key 密钥（Base64）
     * @return 明文
     */
    @Override
    public String decrypt(String cipherText, @Nullable String base64Key) {
        byte[] key = requireKey(base64Key);
        byte[] all = Base64.getDecoder().decode(cipherText);
        if (all.length <= IV_LENGTH) {
            throw new IllegalStateException("SM4 密文长度非法");
        }
        byte[] iv = new byte[IV_LENGTH];
        System.arraycopy(all, 0, iv, 0, IV_LENGTH);
        byte[] cipher = new byte[all.length - IV_LENGTH];
        System.arraycopy(all, IV_LENGTH, cipher, 0, cipher.length);
        cn.hutool.crypto.symmetric.SymmetricCrypto crypto =
                new cn.hutool.crypto.symmetric.SymmetricCrypto(TRANSFORMATION, key).setIv(iv);
        try {
            return crypto.decryptStr(cipher);
        } catch (cn.hutool.crypto.CryptoException e) {
            // 篡改/错误密钥在此暴露（对齐 AesGcmEncryptor 的 ISE 姿势——上层统一包装 CIPHER_DECRYPT_FAILED）
            throw new IllegalStateException("SM4 解密失败（密文被篡改或密钥不匹配）", e);
        }
    }

    /**
     * 密钥校验与解码（空值/非 16 字节 fail-fast——SM4 红线）。
     * @param base64Key 密钥（Base64，可空）
     * @return 密钥字节
     */
    private byte[] requireKey(@Nullable String base64Key) {
        if (CryptoStrings.isBlank(base64Key)) {
            throw new IllegalStateException("SM4 密钥未解析（解析链失效——检查配置/SPI）");
        }
        byte[] key = Base64.getDecoder().decode(base64Key);
        if (key.length != 16) {
            throw new IllegalArgumentException("SM4 密钥必须 16 字节");
        }
        return key;
    }
}
