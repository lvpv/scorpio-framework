package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.hidden.HiddenDomainEvent;
import com.lvpb.scorpio.framework.mq.outbox.InMemoryOutboxStore;
import com.lvpb.scorpio.framework.mq.outbox.OutboxDispatcher;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.support.SampleDomainEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 缺省装配与可靠档启动失败。不连 Redis。
 */
class MqAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ScorpioMqAutoConfiguration.class));

    @BeforeEach
    @AfterEach
    void clearContext() {
        TenantContext.clear();
        UserContext.clear();
        TraceContext.clear();
    }

    @Test
    void defaultsAreLocalBroadcastOffAndDoNotScan() {
        InMemoryOutboxStore store = new InMemoryOutboxStore();
        runner.withBean(OutboxStore.class, () -> store).run(context -> {
            assertThat(context).hasNotFailed();
            ScorpioMqProperties properties = context.getBean(ScorpioMqProperties.class);
            assertThat(properties.getProfile()).isEqualTo(ScorpioMqProperties.Profile.LOCAL);
            assertThat(properties.getBroadcast().isEnabled()).isFalse();
            assertThat(properties.reliableEnabled()).isFalse();
            assertThat(context).hasSingleBean(EventBus.class);
            assertThat(context).doesNotHaveBean(OutboxDispatcher.class);
            assertThat(context).doesNotHaveBean(EventBroadcaster.class);
            EventTypeRegistry registry = context.getBean(EventTypeRegistry.class);
            assertThat(registry.size()).isZero();
            assertThat(registry.resolve(HiddenDomainEvent.class.getAnnotation(
                    com.lvpb.scorpio.framework.core.event.DomainEventType.class).value())).isNull();
            EventBus bus = context.getBean(EventBus.class);
            assertThatThrownBy(() -> bus.publishReliable(new SampleDomainEvent()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getCode())
                    .isEqualTo(10000005001L);
            assertThat(store.size()).isZero();
        });
    }

    @Test
    void explicitPackageAndContributorRegisterEvents() {
        runner.withPropertyValues("scorpio.mq.event-packages[0]=com.lvpb.scorpio.framework.mq.support")
                .withBean(EventTypeContributor.class, () -> (EventTypeContributor) () -> List.of(HiddenDomainEvent.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    EventTypeRegistry registry = context.getBean(EventTypeRegistry.class);
                    assertThat(registry.resolve("mq.test.sample")).isEqualTo(SampleDomainEvent.class);
                    assertThat(registry.resolve("mq.test.hidden")).isEqualTo(HiddenDomainEvent.class);
                });
    }

    @Test
    void reliableWithoutStoreFailsStartup() {
        runner.withPropertyValues("scorpio.mq.profile=reliable").run(context -> {
            assertThat(context).hasFailed();
            assertThat(failureText(context.getStartupFailure())).contains("可靠投递未启用或未提供 OutboxStore");
        });
    }

    @Test
    void outboxEnabledAloneDoesNotOpenReliable() {
        runner.withPropertyValues("scorpio.mq.outbox.enabled=true")
                .withBean(OutboxStore.class, InMemoryOutboxStore::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ScorpioMqProperties properties = context.getBean(ScorpioMqProperties.class);
                    assertThat(properties.reliableEnabled()).isFalse();
                    assertThat(context).doesNotHaveBean(OutboxDispatcher.class);
                });
    }

    @Test
    void reliableWithStoreStartsDispatcher() {
        runner.withPropertyValues("scorpio.mq.profile=reliable")
                .withBean(OutboxStore.class, InMemoryOutboxStore::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(OutboxDispatcher.class);
                });
    }

    @Test
    void reliableRedisFailsWithoutConnecting() {
        runner.withPropertyValues("scorpio.mq.profile=reliable", "scorpio.mq.transport=redis")
                .withBean(OutboxStore.class, InMemoryOutboxStore::new)
                .run(context -> {
                    assertThat(context).hasFailed();
                    String text = failureText(context.getStartupFailure());
                    assertThat(text).contains("对端 ack 能回写同一 Outbox 行");
                    assertThat(text).doesNotContain("Unable to connect");
                });
    }

    private static String failureText(Throwable failure) {
        StringBuilder text = new StringBuilder();
        Throwable current = failure;
        while (current != null) {
            if (current.getMessage() != null) {
                text.append(current.getMessage()).append('\n');
            }
            current = current.getCause();
        }
        return text.toString();
    }
}
