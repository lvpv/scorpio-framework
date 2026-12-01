package com.lvpb.scorpio.framework.crypto.constant;

import java.util.regex.Pattern;

/**
 * crypto 模块常量（配置面契约——单一事实源）
 *
 * <p>配置键 {@code scorpio.crypto.*} 是 EPP 自举 ↔ Properties 绑定 ↔ 业务 yml
 * 三方共同引用的跨文件契约（4.1 字面量常量化纪律），全部收敛本类。</p>
 *
 * @author lvpb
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
     * 密钥自举开关（EPP——true=首启生成 master/global 密钥写自举文件）
     */
    public static final String BOOTSTRAP_ENABLED_PROPERTY = CONFIG_PREFIX + ".bootstrap-enabled";

    /**
     * 自举文件路径配置键（默认 ~/.scorpio/secrets/crypto.properties）
     */
    public static final String BOOTSTRAP_FILE_PROPERTY = CONFIG_PREFIX + ".bootstrap-file";

    /**
     * EPP 注入属性源名（addFirst——重启幂等：先 remove 再 add）
     */
    public static final String BOOTSTRAP_PROPERTY_SOURCE_NAME = "scorpioCryptoBootstrap";

    /**
     * 全局 keyId 默认值（无自举无显式配置时——FPC1 密文头追溯用）
     */
    public static final String GLOBAL_KEY_ID_DEFAULT = "global";

    /**
     * 自举主密钥字节数（32——AES-256 信封；16/24/32 均合法，自举取最高档）
     */
    public static final int MASTER_KEY_BYTES = 32;

    /**
     * 自举全局对称密钥字节数（16——SM4 与 AES-128 双栈通用长度）
     */
    public static final int GLOBAL_KEY_BYTES = 16;

    /**
     * 持久化密文版本前缀（FPC1 格式：FPC1:{ALGO}:{keyId}:{payload}——23 号 Q4 裁决）
     */
    public static final String PERSISTENT_FORMAT_VERSION = "FPC1";

    /**
     * keyId 字符集约束（FPC1 密文头与 EPP 自举共同校验——单一事实源）
     */
    public static final Pattern KEY_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    /**
     * 私有构造（常量类）。
     */
    private CryptoConstants() {
    }
}
