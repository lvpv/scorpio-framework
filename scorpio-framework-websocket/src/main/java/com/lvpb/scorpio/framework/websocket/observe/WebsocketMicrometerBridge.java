package com.lvpb.scorpio.framework.websocket.observe;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 把分项计数同步到 Micrometer。仅在 MeterRegistry 类与 Bean 都在时装配。
 *
 * @author lvpb
 */
public final class WebsocketMicrometerBridge {

    private WebsocketMicrometerBridge() {
    }

    /**
     * @param metrics  进程内计数
     * @param registry Micrometer
     */
    public static void bind(WebsocketMetrics metrics, MeterRegistry registry) {
        if (metrics == null || registry == null) {
            return;
        }
        metrics.bind(name -> registry.counter("scorpio.websocket." + name).increment());
    }
}
