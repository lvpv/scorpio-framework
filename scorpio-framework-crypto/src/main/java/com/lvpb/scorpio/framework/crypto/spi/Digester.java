package com.lvpb.scorpio.framework.crypto.spi;

import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;

/**
 * 散列 SPI（23 号 Q1——摘要/完整性校验）
 *
 * @author lvpb
 */
public interface Digester {

    /**
     * 本实现支持的算法。
     *
     * @return 算法
     */
    HashAlgorithm algorithm();

    /**
     * 计算摘要。
     *
     * @param text 明文
     * @return 摘要十六进制
     */
    String digest(String text);
}
