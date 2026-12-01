package com.lvpb.scorpio.framework.trans.dict;

import org.jspecify.annotations.Nullable;

/**
 * 字典变更事件（33 号 Q5——缓存失效链路的触发器）。
 *
 * <p><b>发布方（Q5 用户裁决：都发）</b>：①官方字典实现自动发（Store 写
 * 操作内聚）；②业务自定义 Provider 变更时手动发布（事件类公开——
 * {@code ApplicationEventPublisher.publishEvent(new DictChangedEvent(...))}
 * 即触发整清，零成本接入失效链）。</p>
 *
 * <p><b>多实例语义</b>：监听方调 TransCache.clearAll → CacheClient 多实例
 * 模式自动 Pub/Sub 广播——全实例全服务失效（微服务三层方案的失效层）。</p>
 *
 * @param dictType 变更的字典类型（null=全量整清）
 * @author lvpb
 */
public record DictChangedEvent(@Nullable String dictType) {
}
