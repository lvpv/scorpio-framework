package com.lvpb.scorpio.framework.crypto.asym;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import java.util.Base64;

import cn.hutool.crypto.SmUtil;
import cn.hutool.crypto.asymmetric.KeyType;
import cn.hutool.crypto.asymmetric.SM2;
import com.lvpb.scorpio.framework.crypto.enums.AsymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.AsymmetricEncryptor;
import org.jspecify.annotations.Nullable;

/**
 * 国密 SM2 非对称加密器（国密栈，BouncyCastle Provider 经 hutool SmUtil）
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class Sm2Encryptor implements AsymmetricEncryptor {

    /**
     * 算法码。
     * @return SM2
     */
    @Override
    public AsymmetricAlgorithm algorithm() {
        return AsymmetricAlgorithm.SM2;
    }

    /**
     * SM2 公钥加密。
     * @param plainText 明文
     * @param base64PublicKey 公钥（Base64）
     * @return 密文（Base64）
     */
    @Override
    public String encryptByPublicKey(String plainText, String base64PublicKey) {
        if (CryptoStrings.isBlank(base64PublicKey)) {
            throw new IllegalArgumentException("SM2 公钥未配置");
        }
        SM2 sm2 = SmUtil.sm2(null, Base64.getDecoder().decode(base64PublicKey));
        return sm2.encryptBase64(plainText, KeyType.PublicKey);
    }

    /**
     * SM2 私钥解密。
     * @param cipherText 密文（Base64）
     * @param base64PrivateKey 私钥（Base64）
     * @return 明文
     */
    @Override
    public String decryptByPrivateKey(String cipherText, @Nullable String base64PrivateKey) {
        if (CryptoStrings.isBlank(base64PrivateKey)) {
            throw new IllegalArgumentException("SM2 私钥未配置");
        }
        SM2 sm2 = SmUtil.sm2(Base64.getDecoder().decode(base64PrivateKey), null);
        return sm2.decryptStr(cipherText, KeyType.PrivateKey);
    }
}