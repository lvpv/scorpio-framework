package com.lvpb.scorpio.framework.crypto.digest;

import com.lvpb.scorpio.framework.core.util.Digests;
import com.lvpb.scorpio.framework.crypto.enums.HashAlgorithm;
import com.lvpb.scorpio.framework.crypto.spi.Digester;

/**
 * SHA-256 散列器——复用 core {@link Digests}，不另走 hutool。
 *
 * @author lvpb
 */
public class Sha256Digester implements Digester {

    @Override
    public HashAlgorithm algorithm() {
        return HashAlgorithm.SHA256;
    }

    @Override
    public String digest(String text) {
        return Digests.sha256(text);
    }
}
