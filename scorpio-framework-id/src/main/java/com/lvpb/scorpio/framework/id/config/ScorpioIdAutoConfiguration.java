package com.lvpb.scorpio.framework.id.config;

import com.lvpb.scorpio.framework.id.constant.IdConstants;
import com.lvpb.scorpio.framework.id.mybatis.ScorpioIdentifierGenerator;
import com.lvpb.scorpio.framework.id.segment.DynamicSegmentRegistry;
import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import lombok.extern.slf4j.Slf4j;
import me.ahoo.cosid.runtime.CosIdRuntime;
import me.ahoo.cosid.segment.RangeStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import java.util.Objects;

/**
 * 发号（雪花/号段）自动装配。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@AutoConfigureAfter(name = "me.ahoo.cosid.spring.autoconfigure.CosIdAutoConfiguration")
@ConditionalOnProperty(prefix = IdConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioIdProperties.class)
public class ScorpioIdAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioIdProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面
     */
    public ScorpioIdAutoConfiguration(ApplicationContext applicationContext,
                                      ScorpioIdProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 动态号段注册表。CosId 运行时和 RangeStore 都在场才注册。
     *
     * @param rangeStore 号段存储（cosid-store-jdbc 注册）
     * @return 注册表
     */
    @Bean
    @ConditionalOnBean({CosIdRuntime.class, RangeStore.class})
    @ConditionalOnMissingBean
    public DynamicSegmentRegistry dynamicSegmentRegistry(RangeStore rangeStore) {
        return new DynamicSegmentRegistry(rangeStore, properties);
    }

    /**
     * ID 门面（业务唯一依赖面）。
     *
     * @param runtimeProvider     CosId 运行时 Provider（可空）
     * @param registryProvider    动态注册表 Provider（可空）
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean
    public ScorpioIdService scorpioIdService(ObjectProvider<CosIdRuntime> runtimeProvider,
                                             ObjectProvider<DynamicSegmentRegistry> registryProvider) {
        return new ScorpioIdService(properties, runtimeProvider.getIfAvailable(),
                registryProvider.getIfAvailable());
    }

    /**
     * MP 桥域（mybatis 在场 + 桥开关开才装配——ASSIGN_ID 全局接管）。
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator")
    @ConditionalOnProperty(prefix = IdConstants.CONFIG_PREFIX, name = "mybatis-bridge-enabled", havingValue = "true", matchIfMissing = true)
    static class MybatisBridgeConfiguration {

        /**
         * MP 桥（IdentifierGenerator——接管 @TableId(ASSIGN_ID)）。
         *
         * @param idService ID 门面
         * @return 桥
         */
        @Bean
        @ConditionalOnMissingBean(com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator.class)
        public ScorpioIdentifierGenerator scorpioIdentifierGenerator(ScorpioIdService idService) {
            return new ScorpioIdentifierGenerator(idService);
        }
    }

    /**
     * 启动收口：自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        Object runtime = applicationContext.getBeanProvider(CosIdRuntime.class).getIfAvailable();
        Object registry = applicationContext.getBeanProvider(DynamicSegmentRegistry.class).getIfAvailable();
        boolean bridgePresent = isMybatisBridgePresent();
        log.info("[scorpio] id 已装配（引擎: {} | 动态号段: {} | MP 桥: {} | "
                        + "注册表容量上限: {} | 单号缺省位数: {}）",
                Objects.nonNull(runtime) ? "CosId 5.0" : "缺席（nextId 进程内兜底——单实例安全）",
                Objects.nonNull(registry) ? "就绪（RangeStore JDBC）" : "未装配（nextFormatted 不可用）",
                bridgePresent ? "ASSIGN_ID 已接管" : "未接管（无 mybatis 或未启用桥）",
                properties.getDynamicRegistryMaxSize(),
                properties.getDefaultSequenceLength());
    }

    /**
     * 探测 MP 桥 Bean（反射避免在无 mybatis classpath 时加载 IdentifierGenerator）。
     *
     * @return true=桥已装配
     */
    private boolean isMybatisBridgePresent() {
        try {
            Class<?> bridgeType = Class.forName(
                    "com.lvpb.scorpio.framework.id.mybatis.ScorpioIdentifierGenerator");
            return Objects.nonNull(applicationContext.getBeanProvider(bridgeType).getIfAvailable());
        } catch (ClassNotFoundException | NoClassDefFoundError ex) {
            return false;
        }
    }
}