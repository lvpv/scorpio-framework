package com.lvpb.scorpio.framework.crypto.key;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import com.lvpb.scorpio.framework.crypto.spi.CryptoKeyEnvelope;
import com.lvpb.scorpio.framework.crypto.spi.CryptoKeyProvider;
import com.lvpb.scorpio.framework.crypto.spi.CryptoKeyProvider.CryptoKeyMaterial;
import com.lvpb.scorpio.framework.crypto.spi.KeySource;
import com.lvpb.scorpio.framework.crypto.spi.KeySource.ResolvedKey;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户密钥源（内置链位 200）
 *
 * <p><b>解析路径</b>：租户上下文 → {@code CryptoKeyProvider} SPI → 信封解包。
 * 三处"未命中"均返回 null 落链下源（全局兜底），属正常业务态：</p>
 * <ul>
 * <li>无租户上下文（单租户部署/内部任务）</li>
 * <li>业务未注册 Provider（租户隔离特性未启用）</li>
 * <li>租户未配置独立密钥（材料返回 null）</li>
 *
 * </ul>
 * <p><b>fail-fast 红线</b>：Provider 在场 + 租户有材料 + 主密钥未配置/解包失败
 * ——非"未命中"而是配置缺陷，直接抛错拒绝（加密体系不静默降级）。</p>
 *
 * <p><b>解包缓存</b>：同 sealedKey 只解包一次（computeIfAbsent 原子去重）——
 * 热路径每次加解密都过链，重复 AES-GCM 解包不可接受；缓存键为密文串，
 * 轮换即换串天然失效，容量=租户数×密钥版本数（有界）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class TenantKeySource implements KeySource {

    /**
     * 无 material.keyId 时的框架侧 keyId 前缀（FPC1 密文头可见——租户归属可追溯）
     */
    private static final String KEY_ID_PREFIX = "tenant-";

    private final @Nullable CryptoKeyProvider provider;
    /**
     * 信封加密器（租户密钥解包）
     */
    private final CryptoKeyEnvelope envelope;
    /**
     * 解包缓存（sealedKey → 明文，computeIfAbsent 原子去重——轮换换串天然失效；有界性=租户数×密钥版本数，热路径契约业务自缓存）
     */
    private final ConcurrentHashMap<String, String> unsealedCache = new ConcurrentHashMap<>();

    /**
     * 构造注入。
     *
     * @param provider 租户密钥 SPI（装配期物化——null=业务未注册，链下走全局兜底）
     * @param envelope 信封加密器（主密钥解包）
     */
    public TenantKeySource(@Nullable CryptoKeyProvider provider, CryptoKeyEnvelope envelope) {
        this.provider = provider;
        this.envelope = envelope;
    }

    /**
     * 按当前租户解析密钥。没有租户、没有 Provider 或没有材料时返回 null。
     *
     * @return 租户密钥；未命中为 null
     */
    @Override
    public @Nullable ResolvedKey resolve() {
        Long tenantId = TenantContext.getTenantId();
        if (Objects.isNull(tenantId) || Objects.isNull(provider)) {
            return null;
        }
        CryptoKeyMaterial material = provider.findByTenant(tenantId);
        if (Objects.isNull(material)) {
            return null;
        }
        String plainKey = unsealedCache.computeIfAbsent(material.encryptedKey(), envelope::unseal);
        String keyId = !CryptoStrings.isBlank(material.keyId())
                ? material.keyId()
                : KEY_ID_PREFIX + tenantId;
        return new ResolvedKey(keyId, plainKey, parseAlgorithm(material.algorithm(), tenantId));
    }

    /**
     * 链位（租户上下文优先于全局兜底）。
     * @return ORDER_TENANT(200)
     */
    @Override
    public int getOrder() {
        return ORDER_TENANT;
    }

    private @Nullable SymmetricAlgorithm parseAlgorithm(@Nullable String code, Long tenantId) {
        if (CryptoStrings.isBlank(code)) {
            return null;
        }
        try {
            return SymmetricAlgorithm.fromCode(code);
        } catch (IllegalArgumentException e) {
            throw new FrameworkException(CryptoReason.ALGORITHM_CONFIG_INVALID,
                    "租户 " + tenantId + " 配置的对称算法不受支持: " + code, e);
        }
    }
}