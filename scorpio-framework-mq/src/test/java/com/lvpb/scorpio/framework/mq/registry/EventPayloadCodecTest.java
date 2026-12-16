package com.lvpb.scorpio.framework.mq.registry;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.mq.support.SampleDomainEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 协议身份往返。空租户不得变成 1。
 */
class EventPayloadCodecTest {

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }

    @Test
    void roundTripKeepsIdentityIncludingNullTenant() {
        TenantContext.setTenantId(42L);
        UserContext.set(UserInfo.builder().userId(7L).build());
        TraceContext.setTraceId("trace-1");
        SampleDomainEvent event = new SampleDomainEvent();
        event.setNote("hello");
        event.setAggregateType("Order");
        event.setAggregateId(3L);
        String eventId = event.getEventId();
        LocalDateTime timestamp = event.getTimestamp();

        String json = EventPayloadCodec.serialize(event);
        JsonNode tree = JsonMapper.builder().build().readTree(json);
        assertThat(tree.get("tenantId").isNull()).isFalse();
        assertThat(tree.get("tenantId").asLong()).isEqualTo(42L);
        assertThat(tree.get("userId").asLong()).isEqualTo(7L);
        assertThat(tree.get("traceId").asString()).isEqualTo("trace-1");
        assertThat(tree.get("eventId").asString()).isEqualTo(eventId);

        TenantContext.setTenantId(1L);
        SampleDomainEvent restored = EventPayloadCodec.deserialize(json, SampleDomainEvent.class);
        assertThat(restored.getEventId()).isEqualTo(eventId);
        assertThat(restored.getTenantId()).isEqualTo(42L);
        assertThat(restored.getUserId()).isEqualTo(7L);
        assertThat(restored.getTraceId()).isEqualTo("trace-1");
        assertThat(restored.getTimestamp()).isEqualTo(timestamp);
        assertThat(restored.getEventType()).isEqualTo("mq.test.sample");
        assertThat(restored.getEventVersion()).isEqualTo(1);
        assertThat(restored.getNote()).isEqualTo("hello");
        assertThat(restored.getAggregateId()).isEqualTo(3L);
    }

    @Test
    void nullTenantStaysNullAndIsWritten() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
        SampleDomainEvent event = new SampleDomainEvent();
        assertThat(event.getTenantId()).isNull();
        String eventId = event.getEventId();
        String json = EventPayloadCodec.serialize(event);
        assertThat(json).contains("\"tenantId\":null");
        assertThat(json).doesNotContain("\"tenantId\":1");

        TenantContext.setTenantId(1L);
        SampleDomainEvent restored = EventPayloadCodec.deserialize(json, SampleDomainEvent.class);
        assertThat(restored.getEventId()).isEqualTo(eventId);
        assertThat(restored.getTenantId()).isNull();
        assertThat(restored.getUserId()).isNull();
        assertThat(restored.getTraceId()).isNull();
    }

    @Test
    void restorerDoesNotReplaceNullTenantWithPlatformTenant() {
        SampleDomainEvent event = new SampleDomainEvent();
        event.rehydrateIdentity(event.getEventId(), null, 4L, "tr", event.getTimestamp(),
                event.getEventType(), event.getEventVersion());
        TenantContext.setTenantId(1L);
        UserContext.set(UserInfo.builder().userId(99L).build());
        TraceContext.setTraceId("old");
        EventContextRestorer.restore(event);
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(UserContext.getUserId()).isEqualTo(4L);
        assertThat(TraceContext.getTraceId()).isEqualTo("tr");
        EventContextRestorer.clear();
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(UserContext.getUserId()).isNull();
        assertThat(TraceContext.getTraceId()).isNull();
    }
}
