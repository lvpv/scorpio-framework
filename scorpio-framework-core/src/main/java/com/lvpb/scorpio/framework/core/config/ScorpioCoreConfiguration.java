package com.lvpb.scorpio.framework.core.config;

import com.lvpb.scorpio.framework.core.spi.SpiContractVerifier;
import com.lvpb.scorpio.framework.core.util.SpringUtils;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * core 基础设施。普通 {@code @Configuration}，由能力模块 {@code @Import}。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@Configuration
public class ScorpioCoreConfiguration implements ApplicationContextAware, SmartInitializingSingleton {

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
        SpringUtils.setContext(applicationContext);
    }

    @Bean
    public SpringUtils scorpioSpringUtils() {
        return new SpringUtils();
    }

    @Bean
    public SpiContractVerifier scorpioSpiContractVerifier() {
        return new SpiContractVerifier(applicationContext);
    }

    @Override
    public void afterSingletonsInstantiated() {
        log.info("[scorpio] core {} 已装配（SpringUtils + SPI 校验器）",
                VersionUtils.resolveRevision(ScorpioCoreConfiguration.class));
    }
}
