package com.lvpb.scorpio.framework.crypto.enums;

import org.springframework.util.StringUtils;

/**
 * 非对称加密算法枚举
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum AsymmetricAlgorithm {

    /**
     * RSA（国际）
     */
    RSA("RSA"),
    /**
     * 国密 SM2
     */
    SM2("SM2");

    /**
     * 算法码（配置值——大小写不敏感解析）
     */
    private final String code;

    AsymmetricAlgorithm(String code) {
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
     * 解析（未知编码抛错——fail-fast）。
     *
     * @param code 配置值
     * @return 算法；null=未配置
     */
    public static AsymmetricAlgorithm fromCode(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        for (AsymmetricAlgorithm algorithm : values()) {
            if (algorithm.code.equalsIgnoreCase(code)) {
                return algorithm;
            }
        }
        throw new IllegalArgumentException("不支持的非对称加密算法: " + code);
    }
}