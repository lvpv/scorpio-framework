package com.lvpb.scorpio.framework.id.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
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
import org.springframework.context.annotation.Import;

/**
 * id 模块自动装配（37 号修订版——适配与治理层收口）。
 *
 * <p><b>装配链</b>：scorpio.id.enabled 缺省 true → CosIdRuntime（cosid.*
 * 原生配置驱动——CosId 自己的 autoconfigure 装配，本类只做 ObjectProvider
 * 消费）→ DynamicSegmentRegistry（RangeStore 可达时装配——需 cosid-store-jdbc
 * 的 DataSource 配置就绪）→ ScorpioIdService 门面（引擎缺席 S-Degrade
 * 进程内兜底）→ MP 桥（mybatis 在场 + mybatis-bridge-enabled 时接管
 * ASSIGN_ID）→ 自知。</p>
 *
 * <p><b>配置分工</b>（D4 修正）：引擎配置（stores/machine/generators）归
 * cosid.* 原生前缀；本类只治理 scorpio 特有项（桥开关/注册表容量/格式化
 * 缺省）。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@AutoConfigureAfter(name = "me.ahoo.cosid.spring.autoconfigure.CosIdAutoConfiguration")
@Import(ScorpioCoreConfiguration.class)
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
     * 动态号段注册表（P1-5 修复：NullBean 模式改条件装配——CosId 运行时与
     * RangeStore 双在场才注册，缺席时 Bean 整体不注册，业务 @ConditionalOnBean
     * 可正常探测[对齐 websocket 36 号 P1-5/trans 33 号 P1-4 已落地形态]；
     * 缺席提示移至自知日志；@AutoConfigureAfter 保证 cosid 先于本模块装配，
     * Bean 探测顺序可靠）。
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
     * ID 门面（对冲层——业务唯一依赖面）。
     *
     * @param runtimeProvider     CosId 运行时 Provider（可空——S-Degrade）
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
        log.info("[scorpio] id {} 已装配（引擎: {} | 动态号段: {} | MP 桥: {} | "
                        + "注册表容量上限: {} | 单号缺省位数: {}）",
                VersionUtils.resolveRevision(ScorpioIdAutoConfiguration.class),
                ObjectUtil.isNotNull(runtime) ? "CosId 5.0" : "缺席（nextId 进程内兜底——单实例安全）",
                ObjectUtil.isNotNull(registry) ? "就绪（RangeStore JDBC）" : "未装配（nextFormatted 不可用）",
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
            return applicationContext.getBeanProvider(bridgeType).getIfAvailable() != null;
        } catch (ClassNotFoundException | NoClassDefFoundError ex) {
            return false;
        }
    }
}
