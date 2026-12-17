package com.lvpb.scorpio.framework.plugin.config;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.feature.CheckingFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.CommunityFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateAspect;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateWebInterceptor;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 插件协议（描述符/签名/特性门）自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = PluginConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioPluginProperties.class)
public class ScorpioPluginAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioPluginProperties properties;

    /**
     * @param applicationContext 上下文
     * @param properties         配置
     */
    public ScorpioPluginAutoConfiguration(ApplicationContext applicationContext, ScorpioPluginProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * @return 社区门禁；业务可声明自己的 {@link FeatureGate} 替换
     */
    @Bean
    @ConditionalOnMissingBean(FeatureGate.class)
    public FeatureGate featureGate() {
        return new CommunityFeatureGate();
    }

    /**
     * @param featureGate 原始门禁
     * @return STRICT 或 STARTUP 快照
     */
    @Bean
    @ConditionalOnMissingBean
    public CheckingFeatureGate checkingFeatureGate(FeatureGate featureGate) {
        return new CheckingFeatureGate(featureGate, properties.getFeatureGate().getCheckMode(), applicationContext);
    }

    /**
     * 全部单例就绪后做启动检查或注册。
     *
     * {@inheritDoc}
     */
    @Override
    public void afterSingletonsInstantiated() {
        FeatureGate gate = applicationContext.getBean(FeatureGate.class);
        boolean web = present("org.springframework.web.servlet.HandlerInterceptor");
        boolean aop = present("org.springframework.aop.aspectj.annotation.AnnotationAwareAspectJAutoProxyCreator");
        if (!web) {
            log.warn("[scorpio][plugin] 未发现 Spring MVC，不注册功能拦截器");
        }
        if (!aop) {
            log.warn("[scorpio][plugin] 未发现 spring-aop，不注册功能切面");
        }
        log.info("[scorpio] plugin 协议已装配（门禁: {}·{} | 宿主: 未装配，需 plugin-runtime 且 host-enabled=true）",
                properties.getFeatureGate().getCheckMode(), gate.edition());
    }

    private boolean present(String className) {
        ClassLoader loader = applicationContext.getClassLoader();
        if (Objects.isNull(loader)) {
            loader = Thread.currentThread().getContextClassLoader();
        }
        try {
            Class.forName(className, false, loader);
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    /**
     * classpath 有 MVC 时注册拦截器。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.web.servlet.config.annotation.WebMvcConfigurer")
    static class FeatureGateWebConfiguration {

        /**
         * @param checking 有效门禁
         * @return MVC 配置
         */
        @Bean
        @ConditionalOnMissingBean(name = "featureGateWebConfigurer")
        public WebMvcConfigurer featureGateWebConfigurer(CheckingFeatureGate checking) {
            return new WebMvcConfigurer() {
                /**
                 * 注册拦截器。
                 *
                 * {@inheritDoc}
                 *
                 * @param registry 注册表
                 */
                @Override
                public void addInterceptors(@NonNull InterceptorRegistry registry) {
                    registry.addInterceptor(new FeatureGateWebInterceptor(checking.effective()))
                            .addPathPatterns("/**");
                }
            };
        }
    }

    /**
     * classpath 有 spring-aop 与 AspectJ 时注册切面。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = {
            "org.aspectj.lang.annotation.Aspect",
            "org.springframework.aop.aspectj.annotation.AnnotationAwareAspectJAutoProxyCreator"
    })
    static class FeatureGateAspectConfiguration {

        /**
         * @param checking 有效门禁
         * @return 切面
         */
        @Bean
        @ConditionalOnMissingBean
        public FeatureGateAspect featureGateAspect(CheckingFeatureGate checking) {
            return new FeatureGateAspect(checking.effective());
        }
    }
}
