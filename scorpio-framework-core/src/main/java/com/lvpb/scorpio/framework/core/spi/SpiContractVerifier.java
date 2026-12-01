package com.lvpb.scorpio.framework.core.spi;

import cn.hutool.core.util.ObjectUtil;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;

/**
 * SPI 契约校验：单例就绪后、流量前 fail-fast。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@RequiredArgsConstructor
public class SpiContractVerifier implements SmartInitializingSingleton {

    private final @NonNull ApplicationContext applicationContext;

    @Override
    public void afterSingletonsInstantiated() {
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Class<?> beanType = applicationContext.getType(beanName);
            if (ObjectUtil.isNull(beanType) || !beanType.isAnnotationPresent(RequireSpi.class)) {
                continue;
            }
            verify(SpiRequirement.from(beanType));
        }
    }

    private void verify(SpiRequirement requirement) {
        List<Class<?>> missing = new ArrayList<>();
        for (Class<?> contract : requirement.required()) {
            if (applicationContext.getBeanNamesForType(contract).length == 0) {
                missing.add(contract);
            }
        }
        if (!missing.isEmpty()) {
            throw new ScorpioSpiMissingException(requirement.module(), missing);
        }
        for (Class<?> contract : requirement.optional()) {
            if (applicationContext.getBeanNamesForType(contract).length == 0) {
                log.warn("[scorpio] 模块 {} 的可选 SPI {} 未提供，按降级策略运行",
                        requirement.module(), contract.getName());
            }
        }
    }
}
