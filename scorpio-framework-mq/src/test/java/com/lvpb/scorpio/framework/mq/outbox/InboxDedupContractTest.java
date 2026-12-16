package com.lvpb.scorpio.framework.mq.outbox;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * InboxDedup 内存契约。不提供生产 Bean，也不包监听器。
 */
class InboxDedupContractTest {

    @Test
    void firstConsumeWinsAndNullTenantIsDistinct() {
        InboxDedup dedup = new InMemoryInboxDedup();
        assertThat(dedup.tryConsume(null, "stock", "e1")).isTrue();
        assertThat(dedup.tryConsume(null, "stock", "e1")).isFalse();
        assertThat(dedup.tryConsume(1L, "stock", "e1")).isTrue();
        assertThat(dedup.tryConsume(null, "billing", "e1")).isTrue();
        assertThat(dedup.tryConsume(1L, "stock", "e1")).isFalse();
    }

    private static final class InMemoryInboxDedup implements InboxDedup {

        private final Set<Key> seen = ConcurrentHashMap.newKeySet();

        @Override
        public boolean tryConsume(Long tenantId, String consumerName, String eventId) {
            return seen.add(new Key(tenantId, consumerName, eventId));
        }

        private record Key(Long tenantId, String consumerName, String eventId) {
        }
    }
}
