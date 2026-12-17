package com.lvpb.scorpio.framework.auth.spi.apikey;

import org.jspecify.annotations.Nullable;

/**
 * API Key 数据 SPI（可选——实现后激活官方 DB 加载模式）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface ApiKeyProvider {

    /**
     * @param apiKey key 值
     * @return 数据；不存在 null
     */
    @Nullable
    ApiKeyData findByApiKey(String apiKey);
}
