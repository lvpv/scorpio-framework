package com.lvpb.scorpio.framework.mq.outbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OutboxStore 行为契约。生产不提供内存实现，子类用测试 Store。
 */
abstract class OutboxStoreContractTest {

    private final AtomicLong ids = new AtomicLong(1);

    protected abstract OutboxStore store();

    protected abstract OutboxAdminStore admin();

    @Test
    void insertSameEventIsIdempotent() {
        OutboxRecord first = record("same", OutboxStatus.PENDING);
        first.setPayload("one");
        store().insert(first);
        OutboxRecord again = record("same", OutboxStatus.PENDING);
        again.setPayload("two");
        again.setId(ids.incrementAndGet());
        store().insert(again);
        assertThat(admin().count(query())).isEqualTo(1);
        assertThat(admin().findByEventId(9L, "same")).get().extracting(OutboxRecord::getPayload).isEqualTo("one");
    }

    @Test
    void claimIsExclusiveUntilLeaseExpires() throws Exception {
        store().insert(record("row", OutboxStatus.PENDING));
        assertThat(store().claimBatch("a", 10, Duration.ofMinutes(5))).hasSize(1);
        assertThat(store().claimBatch("b", 10, Duration.ofMinutes(5))).isEmpty();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            store().insert(record("race", OutboxStatus.PENDING));
            CountDownLatch start = new CountDownLatch(1);
            Future<Integer> left = pool.submit(() -> claimWhenOpen(start, "left"));
            Future<Integer> right = pool.submit(() -> claimWhenOpen(start, "right"));
            start.countDown();
            assertThat(left.get() + right.get()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        OutboxRecord held = record("expired", OutboxStatus.PENDING);
        store().insert(held);
        assertThat(store().claimBatch("a", 10, Duration.ZERO)).extracting(OutboxRecord::getEventId)
                .contains("expired");
        List<OutboxRecord> reclaimed = store().claimBatch("b", 10, Duration.ZERO);
        assertThat(reclaimed).filteredOn(row -> "expired".equals(row.getEventId()))
                .singleElement()
                .extracting(OutboxRecord::getLockOwner)
                .isEqualTo("b");
    }

    @Test
    void smallerUndeliveredSequenceBlocksLarger() {
        OutboxRecord older = aggregate("old", 1L, OutboxStatus.PENDING);
        OutboxRecord newer = aggregate("new", 2L, OutboxStatus.PENDING);
        store().insert(older);
        store().insert(newer);
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1)))
                .extracting(OutboxRecord::getEventId)
                .containsExactly("old");
        assertThat(store().markDelivered(older.getId(), "owner")).isTrue();
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1)))
                .extracting(OutboxRecord::getEventId)
                .containsExactly("new");
    }

    @Test
    void deadFailedNotDueAndFutureAvailableAreNotClaimed() {
        OutboxRecord dead = aggregate("dead", 1L, OutboxStatus.DEAD);
        OutboxRecord blocked = aggregate("blocked", 2L, OutboxStatus.PENDING);
        store().insert(dead);
        store().insert(blocked);
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1))).isEmpty();

        OutboxRecord waiting = record("wait-retry", OutboxStatus.FAILED);
        waiting.setNextRetryTime(LocalDateTime.now().plusHours(1));
        store().insert(waiting);
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1)))
                .extracting(OutboxRecord::getEventId)
                .doesNotContain("wait-retry");
        waiting.setNextRetryTime(LocalDateTime.now().minusSeconds(1));
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1)))
                .extracting(OutboxRecord::getEventId)
                .contains("wait-retry");

        OutboxRecord later = record("later", OutboxStatus.PENDING);
        later.setAvailableAt(LocalDateTime.now().plusHours(1));
        store().insert(later);
        assertThat(store().claimBatch("owner", 10, Duration.ofMinutes(1)))
                .extracting(OutboxRecord::getEventId)
                .doesNotContain("later");
    }

    @Test
    void markReturnsFalseWhenLeaseOwnerDoesNotMatch() {
        OutboxRecord row = record("mark", OutboxStatus.PENDING);
        store().insert(row);
        OutboxRecord claimed = store().claimBatch("owner-a", 10, Duration.ofMinutes(1)).get(0);
        assertThat(store().markDelivered(claimed.getId(), "owner-b")).isFalse();
        assertThat(store().markRetry(claimed.getId(), "owner-b", 1, LocalDateTime.now(), "x")).isFalse();
        assertThat(store().markDead(claimed.getId(), "owner-b", 1, "x")).isFalse();
        assertThat(admin().findByEventId(9L, "mark")).get()
                .extracting(OutboxRecord::getDeliveryStatus)
                .isEqualTo(OutboxStatus.PROCESSING);
        assertThat(store().renewLease(claimed.getId(), "owner-b", Duration.ofMinutes(1))).isFalse();
        assertThat(store().markDelivered(claimed.getId(), "owner-a")).isTrue();
        assertThat(admin().findByEventId(9L, "mark")).get()
                .extracting(OutboxRecord::getDeliveryStatus)
                .isEqualTo(OutboxStatus.DELIVERED);
    }

    @Test
    void metricsCountRealRows() {
        OutboxRecord pending = record("pending", OutboxStatus.PENDING);
        pending.setAvailableAt(LocalDateTime.now().minusMinutes(2));
        store().insert(pending);
        OutboxRecord delivered = record("delivered", OutboxStatus.DELIVERED);
        delivered.setDeliveredTime(LocalDateTime.now());
        store().insert(delivered);
        OutboxRecord failed = record("failed", OutboxStatus.FAILED);
        failed.setNextRetryTime(LocalDateTime.now());
        store().insert(failed);

        OutboxMetrics metrics = admin().metrics(9L);
        assertThat(metrics.pending()).isEqualTo(1);
        assertThat(metrics.failed()).isEqualTo(1);
        assertThat(metrics.deliveredToday()).isEqualTo(1);
        assertThat(metrics.failedToday()).isEqualTo(1);
        assertThat(metrics.oldestPendingAge()).isGreaterThanOrEqualTo(60);
        assertThat(metrics.dead()).isZero();
    }

    private int claimWhenOpen(CountDownLatch start, String owner) throws InterruptedException {
        start.await();
        return store().claimBatch(owner, 10, Duration.ofMinutes(5)).size();
    }

    private OutboxQuery query() {
        return new OutboxQuery(9L, null, null, null, null, null, null, 1, 20);
    }

    protected OutboxRecord record(String eventId, OutboxStatus status) {
        OutboxRecord record = new OutboxRecord();
        record.setId(ids.incrementAndGet());
        record.setTenantId(9L);
        record.setEventId(eventId);
        record.setEventType("mq.test.sample");
        record.setEventVersion(1);
        record.setPayload("{}");
        record.setChecksum("x");
        record.setDeliveryStatus(status);
        record.setRetryCount(0);
        record.setAvailableAt(LocalDateTime.now().minusSeconds(1));
        return record;
    }

    private OutboxRecord aggregate(String eventId, long sequence, OutboxStatus status) {
        OutboxRecord record = record(eventId, status);
        record.setAggregateType("Order");
        record.setAggregateId(5L);
        record.setAggregateSequence(sequence);
        return record;
    }
}
