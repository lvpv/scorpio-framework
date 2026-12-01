package com.lvpb.scorpio.framework.datasource.config;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;

/**
 * Druid 兜底退让环境处理器（15 号规格批次 6 集成实测补记）
 *
 * <p><b>问题</b>（mybatis + datasource 组合的真实缺陷，测试 JVM 挂起实测发现）：
 * mybatis 传递的 druid-spring-boot-4-starter 按 {@code spring.datasource.type}
 * matchIfMissing=true 装配——动态数据源场景只配 {@code spring.datasource.dynamic.*}
 * 而无标准 type → druid 装配 <b>URL 为空的空池</b>：{@code CreateConnectionThread}
 * 为<b>非守护线程且无限重试</b>，轻则刷日志、重则阻塞 JVM 退出（测试 surefire 挂死）。</p>
 *
 * <p><b>机制</b>：检测到 dynamic-ds 激活（存在任何
 * {@code spring.datasource.dynamic.datasource.*} 配置）时，合成
 * {@code spring.datasource.type=HikariDataSource}——druid starter 的显式退让
 * 条件命中（Q-M03"显式 type 退让"语义的自动应用），池由 dynamic-ds 全权管理；
 * 无 dynamic 配置时零干预（单库场景 Druid 兜底照常，06 号裁决不变）。</p>
 *
 * @author lvpb
 */
public class DruidFallbackEnvironmentPostProcessor implements EnvironmentPostProcessor {

    /**
     * 合成属性源名（addFirst 高优先级——用户显式配置仍可经更高优先级源覆盖）
     */
    private static final String PROPERTY_SOURCE_NAME = "scorpioDataSourceDruidFallback";

    /**
     * dynamic-ds 激活检测前缀（存在任一源配置即视为激活）
     */
    private static final String DYNAMIC_PREFIX = "spring.datasource.dynamic.datasource.";

    /**
     * 环境准备期联动合成。
     *
     * @param environment 可配置环境（非 null）
     * @param application 应用
     */
    @Override
    public void postProcessEnvironment(@NonNull ConfigurableEnvironment environment,
                                       @NonNull SpringApplication application) {
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME) || !isDynamicActivated(environment)) {
            return;
        }
        Map<String, Object> props = new HashMap<>(2);
        props.put("spring.datasource.type", "com.zaxxer.hikari.HikariDataSource");
        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, props));
    }

    /**
     * dynamic-ds 激活检测：任一属性源的属性名命中动态源前缀。
     *
     * @param environment 环境
     * @return true 表示存在动态源配置
     */
    private boolean isDynamicActivated(ConfigurableEnvironment environment) {
        return environment.getPropertySources().stream()
                .filter(EnumerablePropertySource.class::isInstance)
                .map(EnumerablePropertySource.class::cast)
                .anyMatch(source -> java.util.Arrays.stream(source.getPropertyNames())
                        .anyMatch(name -> name.startsWith(DYNAMIC_PREFIX)));
    }
}
