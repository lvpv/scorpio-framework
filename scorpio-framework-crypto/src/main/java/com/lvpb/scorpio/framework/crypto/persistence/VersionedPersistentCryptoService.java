package com.lvpb.scorpio.framework.crypto.persistence;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.config.ScorpioCryptoProperties;
import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import com.lvpb.scorpio.framework.crypto.core.EncryptorFactory;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import com.lvpb.scorpio.framework.crypto.key.KeyResolutionChain;
import com.lvpb.scorpio.framework.crypto.spi.KeySource.ResolvedKey;
import org.jspecify.annotations.Nullable;

/**
 * FPC1 版本化持久化加密服务（23 号 Q4 裁决 B——格式+双读进框架，迁移编排归业务）
 *
 * <p><b>写入</b>：恒产 FPC1（{@code FPC1:{ALGO}:{keyId}:{payload}}）——密钥与算法
 * 经解析链取当前生效值（租户覆盖算法优先，否则全局配置默认）；不设 forge 的
 * write-versioned=false 兼容裸密文模式（scorpio 落库即版本化）。</p>
 *
 * <p><b>双读</b>（decrypt 五分支）：</p>
 * <ul>
 *   <li>空值 → 原样保留（DB 空列不加密不报错）</li>
 *   <li>ACTIVE → 按密文头算法 + 解析链密钥解密</li>
 *   <li>LEGACY（非 FPC1 值）→ legacy-read 开关裁决：true=按明文透传（迁移窗口）；
 *   false=fail-closed 抛错（<b>默认</b>——canRetireLegacy 后终态）</li>
 *   <li>STALE_KEY（keyId 非当前）→ fail-closed（轮换后未迁移的行）</li>
 *   <li>UNKNOWN → fail-closed（格式非法）</li>
 * </ul>
 *
 * <p><b>密钥轮换纪律</b>（免历史密钥表的简化设计——两阶段迁移，全程维护窗口管控）：
 * ①开 legacy-read，用 {@link #decrypt} 把旧钥密文回写明文；②切换材料/配置到新钥；
 * ③再跑 {@link #reencrypt} 把明文重新版本化（全库 ACTIVE/EMPTY 后
 * {@code CryptoMigrationReport#canRetireLegacy()} 成立，关 legacy-read）。
 * 顺序：解密回明文（旧钥）→ 换钥 → 重新加密（新钥）。</p>
 *
 * <p><b>热路径</b>：每加密字段值各走一次链解析——各源已自缓存（23 号 Q8 契约），
 * 链成本为 ThreadLocal 读 + 缓存查表。</p>
 *
 * @author lvpb
 */
public class VersionedPersistentCryptoService {

    /**
     * 加密器工厂（算法解析）
     */
    private final EncryptorFactory factory;
    /**
     * 密钥解析链（当前密钥/keyId）
     */
    private final KeyResolutionChain chain;
    /**
     * 配置面（legacy-read 开关）
     */
    private final ScorpioCryptoProperties properties;

    /**
     * 构造注入。
     *
     * @param factory    加密器工厂（算法解析）
     * @param chain      密钥解析链（当前密钥/keyId）
     * @param properties 配置面（legacy-read 开关）
     */
    public VersionedPersistentCryptoService(EncryptorFactory factory,
                                            KeyResolutionChain chain,
                                            ScorpioCryptoProperties properties) {
        this.factory = factory;
        this.chain = chain;
        this.properties = properties;
    }

    /**
     * 加密为 FPC1 版本化密文（空值原样保留）。
     *
     * @param plainText 明文
     * @return FPC1:{ALGO}:{keyId}:{payload}
     */
    public @Nullable String encrypt(@Nullable String plainText) {
        if (CryptoStrings.isBlank(plainText)) {
            return plainText;
        }
        ResolvedKey key = chain.resolve();
        SymmetricAlgorithm algorithm = effectiveAlgorithm(key);
        String payload = factory.symmetric(algorithm).encrypt(plainText, key.base64Key());
        return CryptoConstants.PERSISTENT_FORMAT_VERSION
                + ":" + algorithm.code()
                + ":" + key.keyId()
                + ":" + payload;
    }

    /**
     * 双读解密（空值原样；五分支语义见类注）。
     *
     * @param value 库中值（FPC1 密文/存量明文/空）
     * @return 明文
     */
    public @Nullable String decrypt(@Nullable String value) {
        if (CryptoStrings.isBlank(value)) {
            return value;
        }
        ResolvedKey key = chain.resolve();
        PersistentCiphertext parsed = PersistentCiphertext.inspect(value, key.keyId());
        return switch (parsed.format()) {
            case EMPTY -> value;
            case ACTIVE -> decryptActive(parsed, key);
            case LEGACY -> decryptLegacy(value);
            case STALE_KEY -> throw failure(CryptoReason.PERSISTENT_KEY_MISMATCH, parsed,
                    "密文 keyId=" + parsed.keyId() + " 与当前密钥不匹配");
            case UNKNOWN -> throw failure(CryptoReason.PERSISTENT_FORMAT_INVALID, parsed,
                    CryptoStrings.blankToDefault(parsed.failureReason(), "FPC1 格式非法"));
        };
    }

    /**
     * 重加密（迁移原语——幂等）：非 ACTIVE 值解密后以当前密钥重新版本化；
     * ACTIVE/EMPTY 原样返回。LEGACY 迁移要求 legacy-read 开启（取明文）。
     *
     * @param value 库中值
     * @return 当前密钥版本密文（无需变更时原样返回）
     */
    public @Nullable String reencrypt(@Nullable String value) {
        if (CryptoStrings.isBlank(value)) {
            return value;
        }
        ResolvedKey key = chain.resolve();
        PersistentCiphertext parsed = PersistentCiphertext.inspect(value, key.keyId());
        return switch (parsed.format()) {
            case EMPTY, ACTIVE -> value;
            case LEGACY -> encrypt(decryptLegacy(value));
            case STALE_KEY -> throw failure(CryptoReason.PERSISTENT_KEY_MISMATCH, parsed,
                    "密文 keyId=" + parsed.keyId() + " 与当前密钥不匹配——迁移前请先解密回明文");
            case UNKNOWN -> throw failure(CryptoReason.PERSISTENT_FORMAT_INVALID, parsed,
                    CryptoStrings.blankToDefault(parsed.failureReason(), "FPC1 格式非法"));
        };
    }

    /**
     * 值分类（迁移盘点/报告用——不改数据）。
     *
     * @param value 库中值
     * @return 分类结果（空值归 EMPTY——短路不触发链解析）
     */
    public PersistentCiphertext inspect(@Nullable String value) {
        if (CryptoStrings.isBlank(value)) {
            return new PersistentCiphertext(PersistentCiphertext.Format.EMPTY, null, null, null, null);
        }
        return PersistentCiphertext.inspect(value, currentKeyId());
    }

    /**
     * 当前生效密钥版本标识（core TextEncryptor 契约——轮换追溯）。
     *
     * @return keyId
     */
    public String currentKeyId() {
        return chain.resolve().keyId();
    }

    /**
     * ACTIVE 分支解密（密文头算法 + 解析链密钥；异常包装 CIPHER_DECRYPT_FAILED）。
     * @param parsed 解析结果
     * @param key 当前密钥
     * @return 明文
     */
    private String decryptActive(PersistentCiphertext parsed, ResolvedKey key) {
        SymmetricAlgorithm algorithm = SymmetricAlgorithm.fromCode(parsed.algorithm());
        try {
            return factory.symmetric(algorithm).decrypt(parsed.payload(), key.base64Key());
        } catch (IllegalStateException e) {
            throw new FrameworkException(CryptoReason.CIPHER_DECRYPT_FAILED, e.getMessage(), e);
        }
    }

    /**
     * LEGACY 分支读取策略（开关开=明文透传；关=fail-closed）。
     * @param value 原值
     * @return 明文/原值
     */
    private String decryptLegacy(String value) {
        if (!properties.isLegacyReadEnabled()) {
            throw new FrameworkException(CryptoReason.LEGACY_READ_DISABLED);
        }
        return value;
    }

    /**
     * 生效算法推导（租户覆盖优先 → 全局配置默认）。
     * @param key 密钥材料
     * @return 算法
     */
    private SymmetricAlgorithm effectiveAlgorithm(ResolvedKey key) {
        return key.symmetricAlgorithm() != null
                ? key.symmetricAlgorithm()
                : factory.defaultSymmetricAlgorithm();
    }

    /**
     * 构造 FPC1 失败异常（附 keyId 治理线索——不含 payload 防泄漏）。
     * @param code 异常码
     * @param parsed 解析结果
     * @param message 消息
     * @return 异常
     */
    private FrameworkException failure(CryptoReason code, PersistentCiphertext parsed, String message) {
        return new FrameworkException(code,
                message + "（值前缀: " + CryptoStrings.maxLength("FPC1:" + parsed.algorithm() + ":" + parsed.keyId(), 48) + "）",
                null);
    }
}
