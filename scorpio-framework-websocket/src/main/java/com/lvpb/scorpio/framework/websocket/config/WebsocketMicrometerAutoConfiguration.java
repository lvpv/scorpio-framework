package com.lvpb.scorpio.framework.websocket.config;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMicrometerBridge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Micrometer 在类路径且容器有 MeterRegistry 时，绑定 websocket 分项计数。
 *
 * @author lvpb
 */
@AutoConfiguration(after = ScorpioWebsocketAutoConfiguration.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(prefix = WebsocketConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
public class WebsocketMicrometerAutoConfiguration {

    /**
     * @param metrics  分项计数
     * @param registry Micrometer
     * @return 启动后绑定
     */
    @Bean
    @ConditionalOnBean({WebsocketMetrics.class, MeterRegistry.class})
    SmartInitializingSingleton websocketMicrometerBinder(WebsocketMetrics metrics,
                                                         MeterRegistry registry) {
        return () -> WebsocketMicrometerBridge.bind(metrics, registry);
    }
}
