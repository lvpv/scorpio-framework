package com.lvpb.scorpio.framework.crypto.digest;

import cn.hutool.crypto.SmUtil;
import cn.hutool.crypto.digest.SM3;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.Digester;

/**
 * 国密 SM3 散列器
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class Sm3Digester implements Digester {

    /**
     * hutool SM3 引擎（无状态线程安全——静态单例）
     */
    private static final SM3 ENGINE = SmUtil.sm3();

    /**
     * 算法码。
     * @return SM3
     */
    @Override
    public HashAlgorithm algorithm() {
        return HashAlgorithm.SM3;
    }

    /**
     * SM3 散列。
     * @param text 原文
     * @return 十六进制摘要（64 位字符）
     */
    @Override
    public String digest(String text) {
        return ENGINE.digestHex(text);
    }
}