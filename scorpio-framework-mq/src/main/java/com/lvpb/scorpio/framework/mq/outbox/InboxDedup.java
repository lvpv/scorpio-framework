package com.lvpb.scorpio.framework.mq.outbox;

import org.jspecify.annotations.Nullable;

/**
 * 消费端幂等（无 JDBC）。
 *
 * <p>首次返回 true，以后返回 false。调用方在自己的事务里调用。
 * 没有 Bean 时框架不自动去重，也不包 {@code @EventListener}。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
public interface InboxDedup {

    /**
     * 尝试记下一次消费。
     *
     * @param tenantId     租户，允许 null
     * @param consumerName 消费者名
     * @param eventId      事件 ID
     * @return 首次 true，重复 false
     */
    boolean tryConsume(@Nullable Long tenantId, String consumerName, String eventId);
}
