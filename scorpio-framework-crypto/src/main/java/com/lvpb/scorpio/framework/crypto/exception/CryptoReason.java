package com.lvpb.scorpio.framework.crypto.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * crypto 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum CryptoReason implements FrameworkReason {

    /** 加密密钥未解析——租户 SPI 未命中且全局密钥未配置（fail-closed，禁止明文裸奔） */
    KEY_NOT_RESOLVED("加密密钥未解析——租户 SPI 未命中且全局密钥未配置（fail-closed，禁止明文裸奔）"),

    /** 信封主密钥未配置——租户密钥隔离不可用，请显式配置 scorpio.crypto.master-key */
    MASTER_KEY_REQUIRED("信封主密钥未配置——租户密钥隔离不可用，请显式配置 scorpio.crypto.master-key"),

    /** 加密算法配置不受支持——请检查 scorpio.crypto 三项算法配置或租户密钥材料 */
    ALGORITHM_CONFIG_INVALID("加密算法配置不受支持——请检查 scorpio.crypto 三项算法配置或租户密钥材料"),

    /** 算法实现未注册——请检查对应 Encryptor/Digester SPI Bean */
    ALGORITHM_NOT_REGISTERED("算法实现未注册——请检查对应 Encryptor/Digester SPI Bean"),

    /** 同一算法码注册了多个实现——注册制要求算法码唯一 */
    ALGORITHM_DUPLICATE("同一算法码注册了多个实现——注册制要求算法码唯一"),

    /** 信封解包失败——租户密钥密文损坏或主密钥不匹配，请核对密钥治理记录 */
    UNSEAL_FAILED("信封解包失败——租户密钥密文损坏或主密钥不匹配，请核对密钥治理记录"),

    /** 持久化密文格式非法——FPC1 头不完整或算法/keyId 非法 */
    PERSISTENT_FORMAT_INVALID("持久化密文格式非法——FPC1 头不完整或算法/keyId 非法"),

    /** 密文密钥版本与当前密钥不匹配——轮换后未完成迁移，请执行迁移或核对 keyId 治理 */
    PERSISTENT_KEY_MISMATCH("密文密钥版本与当前密钥不匹配——轮换后未完成迁移，请执行迁移或核对 keyId 治理"),

    /** 非 FPC1 值不可在热路径读取——请用 PersistentCryptoMigrator / reencrypt 迁移后再读 */
    LEGACY_READ_DISABLED("非 FPC1 值不可读取——请先用 PersistentCryptoMigrator（reencrypt）迁移为版本化密文"),

    /** 密文解密失败——载荷被篡改或密钥不匹配 */
    CIPHER_DECRYPT_FAILED("密文解密失败——载荷被篡改或密钥不匹配"),

    /** 同一脱敏类型注册了多个策略实现——类型码必须唯一 */
    DESENSITIZE_DUPLICATE("同一脱敏类型注册了多个策略实现——类型码必须唯一");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    CryptoReason(String message) {
        this.message = message;
    }

    /**
     * 失败原因所属模块的短名。
     *
     * @return 模块短名
     */
    @Override
    public String module() {
        return "crypto";
    }

    /**
     * 稳定原因名，取枚举常量名。
     *
     * @return 原因名
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 给人和日志看的说明。
     *
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}