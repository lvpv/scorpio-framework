package com.lvpb.scorpio.framework.crypto.constant;

import java.util.regex.Pattern;

/**
 * crypto 模块常量（配置面契约——单一事实源）
 *
 * <p>配置键 {@code scorpio.crypto.*} 由 Properties 绑定与业务 yml 共同引用，
 * 全部收敛本类。密钥须使用方显式配置，框架不自举。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class CryptoConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.crypto";

    /**
     * 信封主密钥配置键（Base64 AES 16/24/32 字节——加密租户密钥；永不上库）
     */
    public static final String MASTER_KEY_PROPERTY = CONFIG_PREFIX + ".master-key";

    /**
     * 全局默认对称密钥配置键（Base64——租户未配 SPI 时的解析链兜底）
     */
    public static final String GLOBAL_KEY_PROPERTY = CONFIG_PREFIX + ".global-key";

    /**
     * 全局密钥版本标识配置键（FPC1/轮换追溯）
     */
    public static final String GLOBAL_KEY_ID_PROPERTY = CONFIG_PREFIX + ".global-key-id";

    /**
     * 全局 keyId 默认值（无显式配置时——FPC1 密文头追溯用）
     */
    public static final String GLOBAL_KEY_ID_DEFAULT = "global";

    /**
     * 持久化密文版本前缀（FPC1 格式：FPC1:{ALGO}:{keyId}:{payload}）
     */
    public static final String PERSISTENT_FORMAT_VERSION = "FPC1";

    /**
     * keyId 字符集约束（FPC1 密文头校验——单一事实源）
     */
    public static final Pattern KEY_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    /**
     * 私有构造（常量类）。
     */
    private CryptoConstants() {
    }
}