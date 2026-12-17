package com.lvpb.scorpio.framework.file.spi;

import org.jspecify.annotations.NonNull;

/**
 * 存储密钥密文解密（file 自有 SPI——crypto 在场时由装配桥适配 FPC1）。
 *
 * @author lvpb
 * @since 2026-12-18
 */
@FunctionalInterface
public interface StorageSecretDecryptor {

    /**
     * @param cipher 密文
     * @return 明文
     */
    @NonNull
    String decrypt(@NonNull String cipher);
}
