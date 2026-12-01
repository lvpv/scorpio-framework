package com.lvpb.scorpio.framework.crypto.persistence;

import com.lvpb.scorpio.framework.core.contract.TextEncryptor;

/**
 * core TextEncryptor 契约的 FPC1 承载（11 号 R1-13 上收本意兑现——23 号 Q3 裁决）
 *
 * <p><b>上收目的回顾</b>：接口在 core、实现在 crypto——mybatis 字段加密经
 * {@code ObjectProvider<core.TextEncryptor>} 收集本 Bean，<b>方向永远指向 core</b>，
 * mybatis 与 crypto 互不相识（防反向依赖）。</p>
 *
 * <p>三方法直通 {@link VersionedPersistentCryptoService}：encrypt 恒产 FPC1
 * 版本化密文；decrypt 双读；currentKeyId 即解析链当前 keyId（轮换追溯）。
 * 业务可注册自定义 TextEncryptor Bean 覆盖本实现（S-Default）。</p>
 *
 * @author lvpb
 */
public class Fpc1TextEncryptor implements TextEncryptor {

    /**
     * 版本化服务（三方法直通委托）
     */
    private final VersionedPersistentCryptoService service;

    /**
     * 构造注入。
     *
     * @param service FPC1 版本化服务
     */
    public Fpc1TextEncryptor(VersionedPersistentCryptoService service) {
        this.service = service;
    }

    /**
     * 加密为 FPC1 版本化密文。
     * @param plainText 明文
     * @return FPC1:{ALGO}:{keyId}:{payload}
     */
    @Override
    public String encrypt(String plainText) {
        return service.encrypt(plainText);
    }

    /**
     * 双读解密（五分支语义见服务类注）。
     * @param cipherText 库中值
     * @return 明文
     */
    @Override
    public String decrypt(String cipherText) {
        return service.decrypt(cipherText);
    }

    /**
     * 当前密钥版本标识。
     * @return keyId
     */
    @Override
    public String currentKeyId() {
        return service.currentKeyId();
    }
}
