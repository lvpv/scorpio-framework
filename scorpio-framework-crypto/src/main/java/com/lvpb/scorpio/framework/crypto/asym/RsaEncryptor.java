package com.lvpb.scorpio.framework.crypto.asym;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import java.util.Base64;

import cn.hutool.crypto.asymmetric.RSA;
import com.lvpb.scorpio.framework.crypto.enums.AsymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.AsymmetricEncryptor;
import org.jspecify.annotations.Nullable;

/**
 * RSA 非对称加密器（国际栈，hutool RSA 实现）
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class RsaEncryptor implements AsymmetricEncryptor {

    /**
     * 算法码。
     * @return RSA
     */
    @Override
    public AsymmetricAlgorithm algorithm() {
        return AsymmetricAlgorithm.RSA;
    }

    /**
     * RSA 公钥加密。
     * @param plainText 明文
     * @param base64PublicKey 公钥（Base64）
     * @return 密文（Base64）
     */
    @Override
    public String encryptByPublicKey(String plainText, String base64PublicKey) {
        if (CryptoStrings.isBlank(base64PublicKey)) {
            throw new IllegalArgumentException("RSA 公钥未配置");
        }
        RSA rsa = new RSA(null, Base64.getDecoder().decode(base64PublicKey));
        return rsa.encryptBase64(plainText, cn.hutool.crypto.asymmetric.KeyType.PublicKey);
    }

    /**
     * RSA 私钥解密。
     * @param cipherText 密文（Base64）
     * @param base64PrivateKey 私钥（Base64）
     * @return 明文
     */
    @Override
    public String decryptByPrivateKey(String cipherText, @Nullable String base64PrivateKey) {
        if (CryptoStrings.isBlank(base64PrivateKey)) {
            throw new IllegalArgumentException("RSA 私钥未配置");
        }
        RSA rsa = new RSA(Base64.getDecoder().decode(base64PrivateKey), null);
        return rsa.decryptStr(cipherText, cn.hutool.crypto.asymmetric.KeyType.PrivateKey);
    }
}