package com.lvpb.scorpio.framework.log.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.delivery.LogDelivery;
import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.delivery.SyncDelivery;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityEventType;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.model.Severity;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * LogService 契约：安全段关闭则不写；开启则经 SYNC 落地。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class LogServiceContractTest {

    @Test
    void securityDisabled_skipsStore() {
        RecordingStore store = new RecordingStore();
        ScorpioLogProperties props = new ScorpioLogProperties();
        props.getSecurity().setEnabled(false);
        props.getSecurity().setDelivery("SYNC");
        props.getOperation().setDefaultDelivery("SYNC");
        LogService service = new LogService(props, router(props, store), LogRequestSupport.NOOP);

        service.recordSecurity(
                SecurityEventType.RATE_LIMITED, Severity.WARN, "/api", "reject", "REJECTED", "burst");
        assertTrue(store.securities.isEmpty());
    }

    @Test
    void securityEnabled_writesViaSync() {
        RecordingStore store = new RecordingStore();
        ScorpioLogProperties props = new ScorpioLogProperties();
        props.getSecurity().setEnabled(true);
        props.getSecurity().setDelivery("SYNC");
        props.getOperation().setDefaultDelivery("SYNC");
        LogService service = new LogService(props, router(props, store), LogRequestSupport.NOOP);

        service.recordSecurity(
                SecurityEventType.RATE_LIMITED, Severity.WARN, "/api", "reject", "REJECTED", "burst");
        assertEquals(1, store.securities.size());
        assertEquals("RATE_LIMITED", store.securities.get(0).eventType());
    }

    private static LogDeliveryRouter router(ScorpioLogProperties props, LogStore store) {
        List<LogDelivery> deliveries = List.of(new SyncDelivery(store));
        return new LogDeliveryRouter(props, deliveries);
    }

    private static final class RecordingStore implements LogStore {
        private final List<SecurityLogEntry> securities = new ArrayList<>();

        @Override
        public void saveOperation(OperationLogEntry entry) {
        }

        @Override
        public void saveBatch(List<OperationLogEntry> entries) {
        }

        @Override
        public void saveLogin(LoginLogEntry entry) {
        }

        @Override
        public void saveSecurity(SecurityLogEntry entry) {
            securities.add(entry);
        }
    }
}
