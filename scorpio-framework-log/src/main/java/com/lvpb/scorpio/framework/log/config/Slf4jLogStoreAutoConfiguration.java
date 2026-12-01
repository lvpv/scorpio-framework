package com.lvpb.scorpio.framework.log.config;

import com.lvpb.scorpio.framework.log.spi.LogStore;
import com.lvpb.scorpio.framework.log.store.Slf4jLogStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 在没有任何 {@link LogStore} 时提供结构化日志降级，使 {@code @OperationLog} 仍然生效。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@AutoConfiguration
@AutoConfigureBefore(ScorpioLogAutoConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.log", name = "enabled", matchIfMissing = true)
public class Slf4jLogStoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(Slf4jLogStoreAutoConfiguration.class);

    /**
     * @return 降级存储
     */
    @Bean
    @ConditionalOnMissingBean(LogStore.class)
    public LogStore slf4jLogStore() {
        log.warn("[scorpio][log] 未注册 LogStore，使用 Slf4jLogStore：审计只打结构化日志，不落库");
        return new Slf4jLogStore();
    }
}
