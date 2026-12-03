package com.lvpb.scorpio.framework.auth.spi.apikey;

import org.jspecify.annotations.Nullable;

/**
 * API Key 数据提供者 SPI（18 号规格 Q-O04②——归 oauth，业务实现）
 *
 * <p>ApiKey 表/管理端 CRUD 归平台（sys_apikey 表）——框架桥转译
 * SaApiKeyModel。实现后 Sa-Token 的数据库模式激活
 * （缓存逻辑框架内置——实现侧零缓存代码）。</p>
 *
 * @author lvpb
 */
public interface ApiKeyProvider {

    /**
     * 按 apiKey 值查询模型。
     *
     * @param apiKey key 值
     * @return ApiKeyModel 数据；不存在返回 null
     */
    @Nullable
    ApiKeyData findByApiKey(String apiKey);
}
