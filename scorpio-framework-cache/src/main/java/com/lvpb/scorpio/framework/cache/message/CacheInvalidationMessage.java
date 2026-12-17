package com.lvpb.scorpio.framework.cache.message;

/**
 * MULTI 模式失效广播消息（per-cache RTopic 通道）
 *
 * <p><b>通道与协议</b>：每缓存一个 {@code {物理前缀}:invalidations} RTopic 通道
 * （per-cache 隔离）；消息经 TypedCacheCodec
 * 信封序列化（发布与订阅同 codec 对称）。</p>
 *
 * <p><b>sourceId 自过滤</b>：本实例发布的失效本实例已本地处理（写路径先清后播），
 * 收到自己的消息直接忽略——防线一。</p>
 *
 * @param sourceId 发布实例 ID（UUID——MULTI store 构造时生成）
 * @param key      失效 key（null=整库清空——clear 广播形态）
 * @author lvpb
 * @since 2026-11-27
 */
public record CacheInvalidationMessage(String sourceId, String key) {
}