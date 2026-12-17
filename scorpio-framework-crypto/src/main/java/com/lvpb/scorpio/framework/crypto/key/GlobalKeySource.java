package com.lvpb.scorpio.framework.crypto.key;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.crypto.config.ScorpioCryptoProperties;
import com.lvpb.scorpio.framework.crypto.spi.KeySource;
import com.lvpb.scorpio.framework.crypto.spi.KeySource.ResolvedKey;
import org.jspecify.annotations.Nullable;

/**
 * 全局默认密钥源（内置链位 300——解析链兜底，永远最后）
 *
 * <p>命中条件：配置面 {@code scorpio.crypto.global-key} 非空（显式配置或 EPP
 * 显式配置）。未配置即返回 null → 链尽头 fail-closed（KEY_NOT_RESOLVED，
 * 禁止明文裸奔——加密体系红线）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class GlobalKeySource implements KeySource {

    /**
     * 配置面（global-key/global-key-id 承载）
     */
    private final ScorpioCryptoProperties properties;

    /**
     * 构造注入。
     *
     * @param properties 配置面
     */
    public GlobalKeySource(ScorpioCryptoProperties properties) {
        this.properties = properties;
    }

    /**
     * 读取配置的全局密钥。未配置返回 null，由调用方拒绝加密。
     *
     * @return 全局密钥；未配置为 null
     */
    @Override
    public @Nullable ResolvedKey resolve() {
        if (CryptoStrings.isBlank(properties.getGlobalKey())) {
            return null;
        }
        return new ResolvedKey(properties.getGlobalKeyId(), properties.getGlobalKey(), null);
    }

    /**
     * 链位（内置全局兜底——永远最后）。
     * @return ORDER_GLOBAL(300)
     */
    @Override
    public int getOrder() {
        return ORDER_GLOBAL;
    }
}