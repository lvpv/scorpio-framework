package com.lvpb.scorpio.framework.crypto.spi;

import com.lvpb.scorpio.framework.crypto.enums.AsymmetricAlgorithm;
import org.jspecify.annotations.Nullable;

/**
 * 非对称加密 SPI（23 号 Q1——算法层先备；密钥协商 Q5 将来消费）
 *
 * <p>用途：密钥协商（将来三件套）/数字信封。业务也可直接经
 * AsymmetricEncryptorFactory 使用（公钥加密→私钥解密）。</p>
 *
 * @author lvpb
 */
public interface AsymmetricEncryptor {

    /**
     * 本实现支持的算法。
     *
     * @return 算法
     */
    AsymmetricAlgorithm algorithm();

    /**
     * 公钥加密（Base64 公钥）。
     *
     * @param plainText       明文
     * @param base64PublicKey 公钥
     * @return 密文 Base64
     */
    String encryptByPublicKey(String plainText, String base64PublicKey);

    /**
     * 私钥解密（Base64 私钥）。
     *
     * @param cipherText      密文 Base64
     * @param base64PrivateKey 私钥
     * @return 明文
     */
    String decryptByPrivateKey(String cipherText, @Nullable String base64PrivateKey);
}
