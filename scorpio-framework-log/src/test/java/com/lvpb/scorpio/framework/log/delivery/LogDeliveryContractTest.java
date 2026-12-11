package com.lvpb.scorpio.framework.log.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * 投递路由契约：DEFAULT 解析、缺席降级、Router 计数、SYNC 直写。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class LogDeliveryContractTest {

    @Test
    void resolveMode_defaultUsesConfigured() {
        assertEquals(
                LogDeliveryMode.SYNC,
                LogDeliveryContract.resolveMode(LogDeliveryMode.DEFAULT, LogDeliveryMode.SYNC));
        assertEquals(
                LogDeliveryMode.RELIABLE,
                LogDeliveryContract.resolveMode(LogDeliveryMode.RELIABLE, LogDeliveryMode.ASYNC));
    }

    @Test
    void selectFallback_prefersAsync() {
        StubDelivery sync = new StubDelivery(LogDeliveryMode.SYNC);
        StubDelivery async = new StubDelivery(LogDeliveryMode.ASYNC);
        Map<LogDeliveryMode, LogDelivery> map = new LinkedHashMap<>();
        map.put(LogDeliveryMode.SYNC, sync);
        map.put(LogDeliveryMode.ASYNC, async);
        assertSame(async, LogDeliveryContract.selectFallback(map));
    }

    @Test
    void selectFallback_anyWhenAsyncAbsent() {
        StubDelivery sync = new StubDelivery(LogDeliveryMode.SYNC);
        Map<LogDeliveryMode, LogDelivery> map = Map.of(LogDeliveryMode.SYNC, sync);
        assertSame(sync, LogDeliveryContract.selectFallback(map));
    }

    @Test
    void selectFallback_nullWhenEmpty() {
        assertNull(LogDeliveryContract.selectFallback(Map.of()));
    }

    @Test
    void router_defaultRoutesToConfiguredAsync() {
        StubDelivery async = new StubDelivery(LogDeliveryMode.ASYNC);
        StubDelivery sync = new StubDelivery(LogDeliveryMode.SYNC);
        LogDeliveryRouter router = newRouter(List.of(async, sync), "ASYNC");
        assertSame(async, router.route(LogDeliveryMode.DEFAULT));
        assertEquals(0, router.getDegradedCount());
    }

    @Test
    void router_reliableMissingDegradesToAsync() {
        StubDelivery async = new StubDelivery(LogDeliveryMode.ASYNC);
        LogDeliveryRouter router = newRouter(List.of(async), "ASYNC");
        assertSame(async, router.route(LogDeliveryMode.RELIABLE));
        assertEquals(1, router.getDegradedCount());
        router.route(LogDeliveryMode.RELIABLE);
        assertEquals(2, router.getDegradedCount());
    }

    @Test
    void syncDelivery_writesAllThreeKinds() {
        RecordingStore store = new RecordingStore();
        SyncDelivery delivery = new SyncDelivery(store);
        assertEquals(LogDeliveryMode.SYNC, delivery.mode());

        delivery.deliver(minimalOperation());
        delivery.deliver(minimalLogin());
        delivery.deliver(minimalSecurity());
        assertEquals(1, store.operations.get());
        assertEquals(1, store.logins.get());
        assertEquals(1, store.securities.get());
    }

    private static LogDeliveryRouter newRouter(List<LogDelivery> deliveries, String defaultDelivery) {
        ScorpioLogProperties props = new ScorpioLogProperties();
        props.getOperation().setDefaultDelivery(defaultDelivery);
        return new LogDeliveryRouter(props, deliveries);
    }

    private static OperationLogEntry minimalOperation() {
        return new OperationLogEntry(
                null, null, null, null, null,
                "demo", "CREATE", null, null, null, null, null, null, null,
                null, null, null, null, null,
                true, null, null, null, null, null, null,
                0L, LocalDateTime.now());
    }

    private static LoginLogEntry minimalLogin() {
        return new LoginLogEntry(
                null, null, null, null, "LOGIN", true,
                null, null, null, null, null, null, null, null, null, null, null, null,
                LocalDateTime.now());
    }

    private static SecurityLogEntry minimalSecurity() {
        return new SecurityLogEntry(
                null, null, null, null, "RATE_LIMITED", "WARN",
                null, null, null, null, null, null, null, null,
                LocalDateTime.now(), null, null);
    }

    private static final class StubDelivery implements LogDelivery {
        private final LogDeliveryMode mode;

        private StubDelivery(LogDeliveryMode mode) {
            this.mode = mode;
        }

        @Override
        public LogDeliveryMode mode() {
            return mode;
        }

        @Override
        public void deliver(OperationLogEntry entry) {
        }

        @Override
        public void deliver(LoginLogEntry entry) {
        }

        @Override
        public void deliver(SecurityLogEntry entry) {
        }
    }

    private static final class RecordingStore implements LogStore {
        private final AtomicInteger operations = new AtomicInteger();
        private final AtomicInteger logins = new AtomicInteger();
        private final AtomicInteger securities = new AtomicInteger();

        @Override
        public void saveOperation(OperationLogEntry entry) {
            operations.incrementAndGet();
        }

        @Override
        public void saveBatch(List<OperationLogEntry> entries) {
            operations.addAndGet(entries.size());
        }

        @Override
        public void saveLogin(LoginLogEntry entry) {
            logins.incrementAndGet();
        }

        @Override
        public void saveSecurity(SecurityLogEntry entry) {
            securities.incrementAndGet();
        }
    }
}
