package com.lvpb.scorpio.framework.crypto.enums;

import cn.hutool.core.util.ObjectUtil;

/**
 * 对称加密算法枚举（23 号 Q1——国密/国际双栈混搭）
 *
 * <p><b>加密模式纪律</b>（规避 forge 坑②：ECB 无 IV 同明文同密文——可被频率分析）：
 * AES 走 GCM 认证加密（12 字节随机 IV + 128 位认证标签——密文被改即解密失败）；
 * SM4 走 CBC + 随机 IV（hutool SmUtil 默认 ECB——实现层显式指定 CBC/IV 规避）。</p>
 *
 * @author lvpb
 */
public enum SymmetricAlgorithm {

    /**
     * 国密 SM4（CBC + 随机 IV——16 字节密钥）
     */
    SM4("SM4"),
    /**
     * AES-GCM（12 字节随机 IV + 128 位认证标签——16/24/32 字节密钥；国际）
     */
    AES_GCM("AES_GCM");

    /**
     * 算法码（配置值——大小写不敏感解析）
     */
    private final String code;

    SymmetricAlgorithm(String code) {
        this.code = code;
    }

    /**
     * 编码（配置值/密文格式头）。
     *
     * @return 算法编码
     */
    public String code() {
        return code;
    }

    /**
     * 解析（未知编码抛错——fail-fast）。
     *
     * @param code 配置值（可空——空返回 null 由调用方定默认）
     * @return 算法枚举；null=未配置
     */
    public static SymmetricAlgorithm fromCode(String code) {
        if (ObjectUtil.isNull(code) || code.isBlank()) {
            return null;
        }
        for (SymmetricAlgorithm algorithm : values()) {
            if (algorithm.code.equalsIgnoreCase(code)) {
                return algorithm;
            }
        }
        throw new IllegalArgumentException("不支持的对称加密算法: " + code);
    }
}
