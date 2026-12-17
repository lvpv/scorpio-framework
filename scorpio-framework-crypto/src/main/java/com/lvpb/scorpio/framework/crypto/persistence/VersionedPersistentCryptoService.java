package com.lvpb.scorpio.framework.crypto.persistence;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import com.lvpb.scorpio.framework.crypto.core.EncryptorFactory;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import com.lvpb.scorpio.framework.crypto.key.KeyResolutionChain;
import com.lvpb.scorpio.framework.crypto.spi.KeySource.ResolvedKey;
import org.jspecify.annotations.Nullable;
import java.util.Objects;

/**
 * FPC1 版本化持久化加密服务（格式进框架，迁移编排归业务）
 *
 * <p><b>写入</b>：恒产 FPC1（{@code FPC1:{ALGO}:{keyId}:{payload}}）——密钥与算法
 * 经解析链取当前生效值（租户覆盖算法优先，否则全局配置默认）。</p>
 *
 * <p><b>读取</b>（decrypt 五分支）：</p>
 * <ul>
 * <li>空值 → 原样保留</li>
 * <li>ACTIVE → 按密文头算法 + 解析链密钥解密</li>
 * <li>LEGACY（非 FPC1）→ fail-closed（须先走 {@link #reencrypt} 迁移）</li>
 * <li>STALE_KEY → fail-closed</li>
 * <li>UNKNOWN → fail-closed</li>
 *
 * </ul>
 * <p><b>迁移</b>：显式调用 {@link #reencrypt} 时，LEGACY 按明文包成 FPC1；
 * 密钥轮换请先用旧钥解密回明文再换材料后 reencrypt，勿在热路径透传非 FPC1。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class VersionedPersistentCryptoService {

    private final EncryptorFactory factory;
    private final KeyResolutionChain chain;

    /**
     * @param factory 加密器工厂
     * @param chain   密钥解析链
     */
    public VersionedPersistentCryptoService(EncryptorFactory factory, KeyResolutionChain chain) {
        this.factory = factory;
        this.chain = chain;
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
     * 解密（空值原样；非 FPC1 一律拒绝）。
     *
     * @param value 库中值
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
            case LEGACY -> throw new FrameworkException(CryptoReason.LEGACY_READ_DISABLED);
            case STALE_KEY -> throw failure(CryptoReason.PERSISTENT_KEY_MISMATCH, parsed,
                    "密文 keyId=" + parsed.keyId() + " 与当前密钥不匹配");
            case UNKNOWN -> throw failure(CryptoReason.PERSISTENT_FORMAT_INVALID, parsed,
                    CryptoStrings.blankToDefault(parsed.failureReason(), "FPC1 格式非法"));
        };
    }

    /**
     * 重加密（迁移原语——幂等）：LEGACY 按明文包成当前 FPC1；ACTIVE/EMPTY 原样。
     *
     * @param value 库中值
     * @return 当前密钥版本密文
     */
    public @Nullable String reencrypt(@Nullable String value) {
        if (CryptoStrings.isBlank(value)) {
            return value;
        }
        ResolvedKey key = chain.resolve();
        PersistentCiphertext parsed = PersistentCiphertext.inspect(value, key.keyId());
        return switch (parsed.format()) {
            case EMPTY, ACTIVE -> value;
            case LEGACY -> encrypt(value);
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
     * @return 分类结果
     */
    public PersistentCiphertext inspect(@Nullable String value) {
        if (CryptoStrings.isBlank(value)) {
            return new PersistentCiphertext(PersistentCiphertext.Format.EMPTY, null, null, null, null);
        }
        return PersistentCiphertext.inspect(value, currentKeyId());
    }

    /**
     * 当前生效密钥版本标识。
     *
     * @return keyId
     */
    public String currentKeyId() {
        return chain.resolve().keyId();
    }

    private String decryptActive(PersistentCiphertext parsed, ResolvedKey key) {
        SymmetricAlgorithm algorithm = SymmetricAlgorithm.fromCode(parsed.algorithm());
        try {
            return factory.symmetric(algorithm).decrypt(parsed.payload(), key.base64Key());
        } catch (IllegalStateException e) {
            throw new FrameworkException(CryptoReason.CIPHER_DECRYPT_FAILED, e.getMessage(), e);
        }
    }

    private SymmetricAlgorithm effectiveAlgorithm(ResolvedKey key) {
        return Objects.nonNull(key.symmetricAlgorithm())
                ? key.symmetricAlgorithm()
                : factory.defaultSymmetricAlgorithm();
    }

    private FrameworkException failure(CryptoReason code, PersistentCiphertext parsed, String message) {
        return new FrameworkException(code,
                message + "（值前缀: " + CryptoStrings.maxLength("FPC1:" + parsed.algorithm() + ":" + parsed.keyId(), 48) + "）",
                null);
    }
}