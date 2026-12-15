package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginAutoConfiguration;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 宿主缺省不装配。两个开关都打开后才创建管理器，并且只扫描指定目录。
 */
class PluginRuntimeAssemblyContractTest {

    @TempDir
    Path temp;

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ScorpioPluginAutoConfiguration.class,
                    ScorpioPluginRuntimeAutoConfiguration.class))
            .withPropertyValues("spring.main.banner-mode=off", "spring.jmx.enabled=false");

    @Test
    void hostStaysOffUnlessBothSwitchesAreTrue() {
        assertThat(new ScorpioPluginProperties().getRuntime().isHostEnabled()).isFalse();
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(PluginRuntimeManager.class);
        });
        runner.withPropertyValues("scorpio.plugin.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(PluginRuntimeManager.class);
            assertThat(context).doesNotHaveBean(PluginHandlerMapping.class);
        });
    }

    @Test
    void bothSwitchesCreateManagerAgainstTheConfiguredDirectory() {
        runner.withPropertyValues(
                "scorpio.plugin.enabled=true",
                "scorpio.plugin.runtime.host-enabled=true",
                "scorpio.plugin.descriptor-dir=" + temp.toAbsolutePath()).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(PluginRuntimeManager.class);
            assertThat(context.getBean(PluginRuntimeManager.class).size()).isZero();
            assertThat(context).hasSingleBean(PluginHandlerMapping.class);
        });
    }
}
