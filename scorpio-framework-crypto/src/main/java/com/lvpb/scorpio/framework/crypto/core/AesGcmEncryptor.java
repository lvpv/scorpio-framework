package com.lvpb.scorpio.framework.crypto.core;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import java.util.Base64;

import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.SymmetricEncryptor;
import org.jspecify.annotations.Nullable;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * AES-GCM 认证加密器（23 号规格——国际默认对称栈）
 *
 * <p><b>认证加密语义</b>：密文被篡改即解密失败（GCM 128 位认证标签）——
 * forge AESGCMEncryptor 同款姿势采纳；12 字节随机 IV 前置拼接。</p>
 *
 * <p>密钥 16/24/32 字节（AES-128/192/256）。</p>
 *
 * @author lvpb
 */
public class AesGcmEncryptor implements SymmetricEncryptor {

    /**
     * GCM IV 字节长度（NIST 推荐 12——显式带外无需编码）
     */
    private static final int IV_LENGTH = 12;
    /**
     * GCM 认证标签位数（128 位）
     */
    private static final int TAG_LENGTH_BITS = 128;
    /**
     * 加密变换（GCM 认证加密——密文被篡改即解密失败）
     */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /**
     * 算法码。
     * @return AES_GCM
     */
    @Override
    public SymmetricAlgorithm algorithm() {
        return SymmetricAlgorithm.AES_GCM;
    }

    /**
     * AES-GCM 加密（每次独立随机 IV——Base64(iv‖cipher) 输出）。
     * @param plainText 明文
     * @param base64Key 16/24/32 字节密钥（Base64）
     * @return 密文（Base64(iv‖cipher)）
     */
    @Override
    public String encrypt(String plainText, @Nullable String base64Key) {
        byte[] key = requireKey(base64Key);
        try {
            byte[] iv = new byte[IV_LENGTH];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[IV_LENGTH + encrypted.length];
            System.arraycopy(iv, 0, out, 0, IV_LENGTH);
            System.arraycopy(encrypted, 0, out, IV_LENGTH, encrypted.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("AES-GCM 加密失败", e);
        }
    }

    /**
     * AES-GCM 解密（认证校验——篡改抛 IllegalStateException）。
     * @param cipherText 密文（Base64(iv‖cipher)）
     * @param base64Key 密钥（Base64）
     * @return 明文
     */
    @Override
    public String decrypt(String cipherText, @Nullable String base64Key) {
        byte[] key = requireKey(base64Key);
        byte[] all = Base64.getDecoder().decode(cipherText);
        if (all.length <= IV_LENGTH) {
            throw new IllegalStateException("AES-GCM 密文长度非法");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, all, 0, IV_LENGTH));
            byte[] plain = cipher.doFinal(all, IV_LENGTH, all.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            // 篡改/错误密钥在此暴露（认证加密——不吞）
            throw new IllegalStateException("AES-GCM 解密失败（密文被篡改或密钥不匹配）", e);
        }
    }

    /**
     * 密钥校验与解码（空值/非法长度 fail-fast）。
     * @param base64Key 密钥（Base64，可空）
     * @return 密钥字节
     */
    private byte[] requireKey(@Nullable String base64Key) {
        if (CryptoStrings.isBlank(base64Key)) {
            throw new IllegalStateException("AES-GCM 密钥未解析（解析链失效——检查配置/SPI）");
        }
        byte[] key = Base64.getDecoder().decode(base64Key);
        if (key.length != 16 && key.length != 24 && key.length != 32) {
            throw new IllegalArgumentException("AES 密钥必须 16/24/32 字节");
        }
        return key;
    }
}
