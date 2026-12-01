package com.lvpb.scorpio.framework.test.cache;

import com.lvpb.scorpio.framework.cache.config.ScorpioCacheAutoConfiguration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.redisson.spring.starter.RedissonAutoConfigurationV4;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * cache 装配级集成测试（redisson starter SB4 backlog 清理的守护面——27 号规格登记项）
 *
 * <p><b>验证链</b>：RedissonAutoConfigurationV4（SB4 版本分派装配类——imports 注册面）
 * 经 spring.data.redis 属性自建 RedissonClient → cache 自动装配的 RedissonClient
 * ObjectProvider 解析非空 → CacheRegistry 等核心 Bean 注册。</p>
 *
 * <p><b>背景</b>：scorpio 生态此前所有 Redis 集测为直连形态（Redisson.create），装配级
 * 形态从未验证——2026-11-07 backlog 清理时实证：V4 的 @ConditionalOnClass
 * (DataRedisAutoConfiguration) 硬要求 spring-boot-data-redis 在场（starter 仅
 * optional 不传递——cache pom 已补依赖）。</p>
 *
 * @author lvpb
 */
@Tag("integration")
class CacheWiringTests {

    /**
     * V4 装配链端到端：RedissonClient 自建 + cache 核心 Bean 注册。
     */
    @Test
    void wiringV4RegistersRedissonAndCacheBeans() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RedissonAutoConfigurationV4.class,
                        ScorpioCacheAutoConfiguration.class))
                .withPropertyValues(
                        "spring.data.redis.host=127.0.0.1",
                        "spring.data.redis.port=6379",
                        "spring.data.redis.database=15")
                .run(context -> {
                    assertThat(context).hasSingleBean(org.redisson.api.RedissonClient.class);
                    assertThat(context).hasSingleBean(
                            com.lvpb.scorpio.framework.cache.definition.CacheRegistry.class);
                });
    }

    /**
     * Redis 底座缺席形态：cache 装配不炸启动（24 号 Q8 fail 矩阵——缺席时各域降级）。
     */
    @Test
    void wiringWithoutRedissonStillBoots() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ScorpioCacheAutoConfiguration.class))
                .withPropertyValues("scorpio.cache.enabled=true")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(org.redisson.api.RedissonClient.class);
                    assertThat(context).hasNotFailed();
                });
    }
}
