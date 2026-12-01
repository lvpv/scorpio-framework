package com.lvpb.scorpio.framework.crypto.digest;

import cn.hutool.crypto.digest.DigestUtil;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.Digester;

/**
 * SHA-256 散列器（23 号 Q1——国际栈）
 *
 * @author lvpb
 */
public class Sha256Digester implements Digester {

    /**
     * 算法码。
     * @return SHA256
     */
    @Override
    public HashAlgorithm algorithm() {
        return HashAlgorithm.SHA256;
    }

    /**
     * SHA-256 散列。
     * @param text 原文
     * @return 十六进制摘要（64 位字符）
     */
    @Override
    public String digest(String text) {
        return DigestUtil.sha256Hex(text);
    }
}
