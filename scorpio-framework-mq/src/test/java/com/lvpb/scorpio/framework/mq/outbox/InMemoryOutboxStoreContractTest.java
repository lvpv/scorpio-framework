package com.lvpb.scorpio.framework.mq.outbox;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.support.SampleDomainEvent;
import com.lvpb.scorpio.framework.mq.transport.EventTransport;
import com.lvpb.scorpio.framework.mq.transport.LocalEventTransport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 内存账本上的调度器契约。不连 Redis、Rocket、数据库。
 */
class InMemoryOutboxStoreContractTest extends OutboxStoreContractTest {

    private final InMemoryOutboxStore memory = new InMemoryOutboxStore();
    private final AtomicLong ids = new AtomicLong(1000);

    @Override
    protected OutboxStore store() {
        return memory;
    }

    @Override
    protected OutboxAdminStore admin() {
        return memory;
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }

    @Test
    void nullTenantSequenceIsNotPlatformTenant() {
        assertThat(memory.nextSequence(null, "Order", 1L)).isEqualTo(1L);
        assertThat(memory.nextSequence(null, "Order", 1L)).isEqualTo(2L);
        assertThat(memory.nextSequence(1L, "Order", 1L)).isEqualTo(1L);
    }

    @Test
    void renewFailureDoesNotMarkDeliveredOrCallListener() {
        memory.insert(ready("renew-skip"));
        AtomicInteger calls = new AtomicInteger();
        OutboxDispatcher dispatcher = dispatcher(event -> calls.incrementAndGet());
        memory.allowRenewals(0);
        dispatcher.dispatchRound();
        assertThat(calls).hasValue(0);
        assertThat(admin().findByEventId(9L, "renew-skip")).get()
                .extracting(OutboxRecord::getDeliveryStatus)
                .isEqualTo(OutboxStatus.PROCESSING);
    }

    @Test
    void renewFailureInsideListenerDoesNotMarkDelivered() {
        memory.insert(ready("renew-during"));
        AtomicInteger calls = new AtomicInteger();
        OutboxDispatcher dispatcher = dispatcher(event -> calls.incrementAndGet());
        memory.allowRenewals(1);
        dispatcher.dispatchRound();
        assertThat(calls).hasValue(1);
        assertThat(admin().findByEventId(9L, "renew-during")).get()
                .extracting(OutboxRecord::getDeliveryStatus)
                .isEqualTo(OutboxStatus.PROCESSING);
    }

    @Test
    void contextIsSetOnlyAroundListenerAndClearedBeforeMark() {
        TenantContext.setTenantId(7L);
        UserContext.set(UserInfo.builder().userId(8L).build());
        TraceContext.setTraceId("tr-1");
        SampleDomainEvent event = new SampleDomainEvent();
        event.setNote("n");
        String eventId = event.getEventId();
        memory.insert(fromEvent(event));
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
        TenantContext.setTenantId(1L);

        AtomicLong seenTenant = new AtomicLong(-1);
        AtomicReference<Long> seenUser = new AtomicReference<>();
        AtomicReference<String> seenTrace = new AtomicReference<>();
        OutboxDispatcher dispatcher = dispatcher(published -> {
            seenTenant.set(TenantContext.getTenantId() == null ? -1L : TenantContext.getTenantId());
            seenUser.set(UserContext.getUserId());
            seenTrace.set(TraceContext.getTraceId());
        });
        dispatcher.dispatchRound();

        assertThat(seenTenant).hasValue(7L);
        assertThat(seenUser).hasValue(8L);
        assertThat(seenTrace).hasValue("tr-1");
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(UserContext.getUserId()).isNull();
        assertThat(TraceContext.getTraceId()).isNull();
        assertThat(memory.markObserved()).isTrue();
        assertThat(memory.tenantAtMark()).isNull();
        assertThat(admin().findByEventId(7L, eventId)).get()
                .extracting(OutboxRecord::getDeliveryStatus)
                .isEqualTo(OutboxStatus.DELIVERED);
    }

    @Test
    void checksumMismatchUnknownTypeAndBadPayloadGoDeadWithoutListener() {
        AtomicInteger calls = new AtomicInteger();
        OutboxDispatcher dispatcher = dispatcher(event -> calls.incrementAndGet());

        OutboxRecord checksum = ready("bad-sum");
        checksum.setChecksum("not-the-checksum");
        memory.insert(checksum);
        OutboxRecord unknown = ready("unknown");
        unknown.setEventType("missing.type");
        memory.insert(unknown);
        OutboxRecord broken = ready("broken");
        broken.setPayload("{");
        broken.setChecksum(EventPayloadCodec.sha256("{"));
        memory.insert(broken);
        OutboxRecord version = ready("version");
        version.setEventVersion(9);
        memory.insert(version);

        dispatcher.dispatchRound();
        assertThat(calls).hasValue(0);
        assertThat(statusOf("bad-sum")).isEqualTo(OutboxStatus.DEAD);
        assertThat(statusOf("unknown")).isEqualTo(OutboxStatus.DEAD);
        assertThat(statusOf("broken")).isEqualTo(OutboxStatus.DEAD);
        assertThat(statusOf("version")).isEqualTo(OutboxStatus.DEAD);
    }

    private OutboxStatus statusOf(String eventId) {
        return admin().findByEventId(9L, eventId).orElseThrow().getDeliveryStatus();
    }

    private OutboxDispatcher dispatcher(ApplicationEventPublisher publisher) {
        EventTypeRegistry registry = new EventTypeRegistry(Map.of("mq.test.sample", SampleDomainEvent.class));
        EventTransport transport = new LocalEventTransport(publisher);
        return new OutboxDispatcher(memory, transport, registry, new ScorpioMqProperties(), MqMetrics.NOOP);
    }

    private OutboxRecord ready(String eventId) {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
        SampleDomainEvent event = new SampleDomainEvent();
        event.setNote(eventId);
        OutboxRecord record = fromEvent(event);
        record.setEventId(eventId);
        record.setTenantId(9L);
        return record;
    }

    private OutboxRecord fromEvent(SampleDomainEvent event) {
        String payload = EventPayloadCodec.serialize(event);
        OutboxRecord record = new OutboxRecord();
        record.setId(ids.incrementAndGet());
        record.setTenantId(event.getTenantId());
        record.setEventId(event.getEventId());
        record.setEventType(event.getEventType());
        record.setEventVersion(event.getEventVersion());
        record.setPayload(payload);
        record.setChecksum(EventPayloadCodec.sha256(payload));
        record.setDeliveryStatus(OutboxStatus.PENDING);
        record.setRetryCount(0);
        record.setAvailableAt(LocalDateTime.now().minusSeconds(1));
        record.setTraceId(event.getTraceId());
        return record;
    }
}
