package com.lvpb.scorpio.framework.websocket.observe;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebsocketMicrometerBridgeTest {

    @Test
    void bindIncrementsMicrometerCounters() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        WebsocketMicrometerBridge.bind(metrics, registry);
        metrics.accepted();
        metrics.undelivered();
        assertThat(registry.counter("scorpio.websocket.accepted").count()).isEqualTo(1.0);
        assertThat(registry.counter("scorpio.websocket.undelivered").count()).isEqualTo(1.0);
        assertThat(metrics.acceptedCount()).isEqualTo(1);
    }
}
