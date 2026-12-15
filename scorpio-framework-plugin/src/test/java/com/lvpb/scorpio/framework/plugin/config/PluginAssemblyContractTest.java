package com.lvpb.scorpio.framework.plugin.config;

import com.lvpb.scorpio.framework.plugin.feature.CheckingFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateAspect;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AnnotationAwareAspectJAutoProxyCreator;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 装配契约：总开关缺省不创建协议 Bean；MVC 与 spring-aop 不在时不注册对应 Bean。
 */
class PluginAssemblyContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ScorpioPluginAutoConfiguration.class))
            .withPropertyValues("spring.main.banner-mode=off", "spring.jmx.enabled=false");

    @Test
    void enabledDefaultsToOffAndCreatesNoBeans() {
        ScorpioPluginProperties properties = new ScorpioPluginProperties();
        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getRuntime().isHostEnabled()).isFalse();

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(FeatureGate.class);
            assertThat(context).doesNotHaveBean(CheckingFeatureGate.class);
            assertThat(context).doesNotHaveBean(FeatureGateAspect.class);
            assertThat(context).doesNotHaveBean("featureGateWebConfigurer");
            assertThat(context).doesNotHaveBean("pluginRuntimeManager");
        });
    }

    @Test
    void enabledRegistersGateInterceptorAndAspectWhenMvcAndAopPresent() {
        runner.withPropertyValues("scorpio.plugin.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(FeatureGate.class);
            assertThat(context).hasSingleBean(CheckingFeatureGate.class);
            assertThat(context.getBean(FeatureGate.class).edition()).isEqualTo("community");
            assertThat(context).hasBean("featureGateWebConfigurer");
            assertThat(context).hasSingleBean(FeatureGateAspect.class);
            assertThat(context).doesNotHaveBean("pluginRuntimeManager");
        });
    }

    @Test
    void missingMvcDoesNotRegisterInterceptor() {
        runner.withClassLoader(new FilteredClassLoader(WebMvcConfigurer.class))
                .withPropertyValues("scorpio.plugin.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(FeatureGate.class);
                    assertThat(context).doesNotHaveBean("featureGateWebConfigurer");
                });
    }

    @Test
    void missingSpringAopDoesNotRegisterAspect() {
        runner.withClassLoader(new FilteredClassLoader(AnnotationAwareAspectJAutoProxyCreator.class))
                .withPropertyValues("scorpio.plugin.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(FeatureGate.class);
                    assertThat(context).doesNotHaveBean(FeatureGateAspect.class);
                });
    }
}
