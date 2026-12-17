package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginAutoConfiguration;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.delivery.PackageSignatureVerifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/**
 * 插件运行时宿主自动装配。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@Slf4j
@AutoConfiguration(after = ScorpioPluginAutoConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.plugin", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "scorpio.plugin.runtime", name = "host-enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioPluginProperties.class)
public class ScorpioPluginRuntimeAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioPluginProperties properties;

    /**
     * @param applicationContext 宿主
     * @param properties         协议配置
     */
    public ScorpioPluginRuntimeAutoConfiguration(ApplicationContext applicationContext,
                                                 ScorpioPluginProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * @return 空的公开 API 清单。DataSource 即使被加入也不会暴露
     */
    @Bean
    @ConditionalOnMissingBean
    public PluginApiCatalog pluginApiCatalog() {
        return PluginApiCatalog.none();
    }

    /**
     * @param catalog 可注入类型
     * @return 运行时管理器
     */
    @Bean(destroyMethod = "shutdownAll")
    @ConditionalOnMissingBean
    public PluginRuntimeManager pluginRuntimeManager(PluginApiCatalog catalog) {
        ScorpioPluginProperties.Runtime runtime = properties.getRuntime();
        return new PluginRuntimeManager(applicationContext, catalog, PackageSignatureVerifier.ED25519,
                runtime.getTrustedKeys(), properties.getPackageLimits(), runtime.getHealthTimeout(),
                runtime.getSwapGrace());
    }

    /**
     * @param runtimeManager 管理器
     * @return 路径解析
     */
    @Bean
    @ConditionalOnMissingBean
    public PluginRequestRouter pluginRequestRouter(PluginRuntimeManager runtimeManager) {
        return new PluginRequestRouter(runtimeManager);
    }

    /**
     * 全部单例就绪后做启动检查或注册。
     *
     * {@inheritDoc}
     */
    @Override
    public void afterSingletonsInstantiated() {
        PluginRuntimeManager manager = applicationContext.getBean(PluginRuntimeManager.class);
        Path directory = Path.of(properties.getDescriptorDir());
        int loaded = 0;
        for (PluginJarDiscovery.DiscoveredPlugin plugin : PluginJarDiscovery.scan(directory)) {
            try {
                manager.install(plugin.descriptor(), plugin.jar());
                loaded++;
            } catch (RuntimeException ex) {
                log.error("[scorpio][plugin] 插件未进入运行 {}: {}", plugin.descriptor().id(), ex.getMessage());
            }
        }
        log.info("[scorpio][plugin] 宿主装载结束（运行中 {}，目录 {}）", manager.size(), directory);
        if (loaded == 0) {
            log.info("[scorpio][plugin] 没有插件进入运行");
        }
    }

    /**
     * 有 Spring MVC 时注册前缀映射。
     * <p>嵌套类仅有 {@code @Configuration}，会被宿主 {@code @ComponentScan(com.lvpb.scorpio)}
     * 单独扫到；必须自带开关条件。不在嵌套类上用 {@code @ConditionalOnBean(Router)}——
     * 同 AutoConfiguration 内兄弟 Bean 对嵌套条件常不可见，改由方法参数注入。</p>
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.web.servlet.HandlerMapping")
    @ConditionalOnProperty(prefix = "scorpio.plugin.runtime", name = "host-enabled", havingValue = "true")
    static class PluginWebConfiguration {

        /**
         * @param router 路径解析
         * @return MVC 映射
         */
        @Bean
        @ConditionalOnMissingBean
        public PluginHandlerMapping pluginHandlerMapping(PluginRequestRouter router) {
            return new PluginHandlerMapping(router);
        }
    }
}
