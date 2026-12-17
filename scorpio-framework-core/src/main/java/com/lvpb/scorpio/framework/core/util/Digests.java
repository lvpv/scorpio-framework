package com.lvpb.scorpio.framework.core.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * SHA-256 十六进制摘要。mq、open、protection 共用，不再各自写一份。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Digests {

    /**
     * 字符串按 UTF-8 做 SHA-256。null 当空串。
     *
     * @param value 原文
     * @return 小写十六进制
     */
    public static String sha256(String value) {
        byte[] raw = Objects.isNull(value) ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        return sha256(raw);
    }

    /**
     * 字节做 SHA-256。null 当空数组。
     *
     * @param value 原文
     * @return 小写十六进制
     */
    public static String sha256(byte[] value) {
        try {
            byte[] raw = Objects.isNull(value) ? new byte[0] : value;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", ex);
        }
    }
}
