package com.lvpb.scorpio.framework.mq.publish;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import com.lvpb.scorpio.framework.mq.outbox.InMemoryOutboxStore;
import com.lvpb.scorpio.framework.mq.outbox.OutboxRecord;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.support.SampleDomainEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 事务发布、local 拒绝落账、广播恰好一次。
 */
class SpringEventBusTest {

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }

    @Test
    void publishWaitsForCommitAndSkipsRollback() {
        AtomicInteger calls = new AtomicInteger();
        SpringEventBus bus = bus(event -> calls.incrementAndGet(), null, null, localProperties(), transactionManager());
        TransactionTemplate template = new TransactionTemplate(transactionManager());
        template.executeWithoutResult(status -> {
            bus.publish(new SampleDomainEvent());
            assertThat(calls).hasValue(0);
        });
        assertThat(calls).hasValue(1);

        template.executeWithoutResult(status -> {
            bus.publish(new SampleDomainEvent());
            status.setRollbackOnly();
        });
        assertThat(calls).hasValue(1);
    }

    @Test
    void nestedPublishInsideAfterCommitStillDelivers() {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<SpringEventBus> self = new AtomicReference<>();
        SpringEventBus bus = bus(event -> {
            if (calls.incrementAndGet() == 1) {
                self.get().publish(new SampleDomainEvent());
            }
        }, null, null, localProperties(), transactionManager());
        self.set(bus);
        new TransactionTemplate(transactionManager()).executeWithoutResult(status -> bus.publish(new SampleDomainEvent()));
        assertThat(calls).hasValue(2);
    }

    @Test
    void localReliableMethodsDoNotWriteAndThrowLockedCode() {
        InMemoryOutboxStore store = new InMemoryOutboxStore();
        ScorpioMqProperties properties = localProperties();
        SpringEventBus bus = bus(event -> {
        }, store, null, properties, null);
        SampleDomainEvent event = new SampleDomainEvent();
        assertThatThrownBy(() -> bus.publishReliable(event))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(10000005001L);
        assertThatThrownBy(() -> bus.publishDelayed(event, Duration.ofSeconds(1)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(10000005001L);
        assertThatThrownBy(() -> bus.publishBatch(java.util.List.of(event)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(10000005001L);
        assertThatThrownBy(() -> bus.publishBatch(java.util.List.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(10000005001L);
        assertThat(store.size()).isZero();
    }

    @Test
    void reliableWriteKeepsNullTenantAndRunsInsideTransaction() {
        InMemoryOutboxStore store = new InMemoryOutboxStore() {
            @Override
            public void insertBatch(java.util.List<OutboxRecord> records) {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                super.insertBatch(records);
            }
        };
        SpringEventBus bus = bus(event -> {
        }, store, null, reliableProperties(), transactionManager());
        TenantContext.clear();
        SampleDomainEvent event = new SampleDomainEvent();
        event.setAggregateType("Order");
        event.setAggregateId(8L);
        assertThat(event.getTenantId()).isNull();
        bus.publishReliable(event);
        OutboxRecord row = store.findByEventId(null, event.getEventId()).orElseThrow();
        assertThat(row.getTenantId()).isNull();
        assertThat(row.getId()).isNotNull();
        assertThat(row.getAggregateSequence()).isEqualTo(1L);

        SampleDomainEvent otherTenant = new SampleDomainEvent();
        otherTenant.rehydrateIdentity(otherTenant.getEventId(), 1L, null, null,
                otherTenant.getTimestamp(), otherTenant.getEventType(), otherTenant.getEventVersion());
        otherTenant.setAggregateType("Order");
        otherTenant.setAggregateId(8L);
        bus.publishReliable(otherTenant);
        assertThat(store.findByEventId(1L, otherTenant.getEventId()).orElseThrow().getAggregateSequence())
                .isEqualTo(1L);
    }

    @Test
    void reliableWriteUsesCallerTransaction() {
        InMemoryOutboxStore store = new InMemoryOutboxStore();
        SpringEventBus bus = bus(event -> {
        }, store, null, reliableProperties(), transactionManager());
        AtomicBoolean writtenInside = new AtomicBoolean();
        new TransactionTemplate(transactionManager()).executeWithoutResult(status -> {
            bus.publishReliable(registeredEvent());
            writtenInside.set(store.size() == 1);
        });
        assertThat(writtenInside).isTrue();
    }

    @Test
    void broadcastDisabledThrowsAndEnabledWithoutRedisPublishesOnce() {
        AtomicInteger calls = new AtomicInteger();
        ScorpioMqProperties closed = localProperties();
        SpringEventBus off = bus(event -> calls.incrementAndGet(), null, null, closed, null);
        assertThatThrownBy(() -> off.publishBroadcast(registeredEvent()))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(MqReason.EVENT_BROADCAST_DISABLED);
        assertThat(calls).hasValue(0);

        ScorpioMqProperties opened = localProperties();
        opened.getBroadcast().setEnabled(true);
        SpringEventBus on = bus(event -> calls.incrementAndGet(), null, null, opened, null);
        on.publishBroadcast(registeredEvent());
        assertThat(calls).hasValue(1);
        assertThat(on.broadcastFallbackCount()).isEqualTo(1);

        SpringEventBus failing = bus(event -> calls.incrementAndGet(), null,
                (event, type, payload) -> {
                    throw new IllegalStateException("redis down");
                }, opened, null);
        failing.publishBroadcast(registeredEvent());
        assertThat(calls).hasValue(2);
        assertThat(failing.broadcastFallbackCount()).isEqualTo(1);
    }

    private SampleDomainEvent registeredEvent() {
        TenantContext.clear();
        return new SampleDomainEvent();
    }

    private ScorpioMqProperties localProperties() {
        ScorpioMqProperties properties = new ScorpioMqProperties();
        properties.setProfile(ScorpioMqProperties.Profile.LOCAL);
        properties.getBroadcast().setEnabled(false);
        return properties;
    }

    private ScorpioMqProperties reliableProperties() {
        ScorpioMqProperties properties = localProperties();
        properties.setProfile(ScorpioMqProperties.Profile.RELIABLE);
        return properties;
    }

    private SpringEventBus bus(ApplicationEventPublisher publisher, OutboxStore store,
                               EventBroadcaster broadcaster, ScorpioMqProperties properties,
                               PlatformTransactionManager transactionManager) {
        EventTypeRegistry registry = new EventTypeRegistry(Map.of("mq.test.sample", SampleDomainEvent.class));
        return new SpringEventBus(publisher, provider(OutboxStore.class, store),
                provider(EventBroadcaster.class, broadcaster), registry, properties,
                transactionManager, MqMetrics.NOOP);
    }

    private static <T> ObjectProvider<T> provider(Class<T> type, T bean) {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        if (bean != null) {
            factory.registerSingleton(type.getName(), bean);
        }
        return factory.getBeanProvider(type);
    }

    private static PlatformTransactionManager transactionManager() {
        return new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
    }
}
