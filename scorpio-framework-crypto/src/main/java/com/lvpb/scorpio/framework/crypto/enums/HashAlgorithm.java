package com.lvpb.scorpio.framework.crypto.enums;

import org.springframework.util.StringUtils;

/**
 * 散列算法枚举
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum HashAlgorithm {

    /**
     * 国密 SM3
     */
    SM3("SM3"),
    /**
     * SHA-256（国际）
     */
    SHA256("SHA256");

    /**
     * 算法码（配置值——大小写不敏感解析）
     */
    private final String code;

    HashAlgorithm(String code) {
        this.code = code;
    }

    /**
     * 编码。
     *
     * @return 算法编码
     */
    public String code() {
        return code;
    }

    /**
     * 解析。
     *
     * @param code 配置值
     * @return 算法；null=未配置
     */
    public static HashAlgorithm fromCode(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        for (HashAlgorithm algorithm : values()) {
            if (algorithm.code.equalsIgnoreCase(code)) {
                return algorithm;
            }
        }
        throw new IllegalArgumentException("不支持的散列算法: " + code);
    }
}