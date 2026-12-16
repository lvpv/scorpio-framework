package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 与 websocket 相同：Micrometer 在类路径且容器有 {@link MeterRegistry} 时才计数。
 *
 * @author lvpb
 */
@AutoConfiguration(before = ScorpioMqAutoConfiguration.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
public class MqMicrometerAutoConfiguration {

    /**
     * @param registry Micrometer
     * @return 计数
     */
    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(MqMetrics.class)
    public MqMetrics mqMetrics(MeterRegistry registry) {
        return name -> registry.counter(name).increment();
    }
}
