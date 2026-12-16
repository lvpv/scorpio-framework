package com.lvpb.scorpio.framework.log.config;

import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import com.lvpb.scorpio.framework.log.aspect.OperationLogAspect;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import com.lvpb.scorpio.framework.log.store.Slf4jLogStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class LogWebOptionalContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    Slf4jLogStoreAutoConfiguration.class,
                    ScorpioLogAutoConfiguration.class));

    @Test
    void startsWithSlf4jStoreAndAspect() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(LogStore.class);
            assertThat(ctx.getBean(LogStore.class)).isInstanceOf(Slf4jLogStore.class);
            assertThat(ctx).hasSingleBean(OperationLogAspect.class);
            assertThat(ctx).hasSingleBean(LogRequestSupport.class);
        });
    }

    @Test
    void noOpRequestSupportNeverExcludes() {
        assertThat(LogRequestSupport.NOOP.excluded(java.util.List.of("/health"))).isFalse();
        assertThat(LogRequestSupport.NOOP.collect()).isNull();
        assertThat(LogRequestSupport.NOOP.clientIp()).isNull();
    }
}
