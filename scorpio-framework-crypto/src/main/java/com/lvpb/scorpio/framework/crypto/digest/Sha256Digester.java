package com.lvpb.scorpio.framework.crypto.digest;

import com.lvpb.scorpio.framework.core.util.Digests;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.Digester;

/**
 * SHA-256 散列器——复用 core {@link Digests}，不另走 hutool。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class Sha256Digester implements Digester {

    /**
     * 算法码。
     *
     * @return SHA-256
     */
    @Override
    public HashAlgorithm algorithm() {
        return HashAlgorithm.SHA256;
    }

    /**
     * 计算 SHA-256 摘要。
     *
     * @param text 原文
     * @return 十六进制摘要
     */
    @Override
    public String digest(String text) {
        return Digests.sha256(text);
    }
}