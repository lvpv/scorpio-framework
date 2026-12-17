package com.lvpb.scorpio.framework.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.lvpb.scorpio.framework.cache.config.ScorpioCacheAutoConfiguration;
import com.lvpb.scorpio.framework.cache.definition.CacheRegistry;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.spring.starter.RedissonAutoConfigurationV4;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * cache 装配级集成测试（redisson starter SB4 backlog 清理的守护面——27 号规格登记项）
 *
 * <p><b>验证链</b>：classpath 上存在 {@link RedissonAutoConfigurationV4}；预置
 * {@link RedissonClient} 时 V4 因 {@code @ConditionalOnMissingBean} 不另建连接；
 * cache 的 {@code ObjectProvider} 解析非空 → {@link CacheRegistry} 等核心 Bean 注册。</p>
 *
 * <p>不直连本机 Redis：本地/CI 常见 {@code requirepass}，装配守护不应依赖真实实例。</p>
 *
 * @author lvpb
 */
@Tag("integration")
class CacheWiringTests {

    /**
     * V4 与 cache 共存：已有 RedissonClient 时装配不炸，且 cache 核心 Bean 注册。
     */
    @Test
    void wiringV4RegistersRedissonAndCacheBeans() {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:6379");
        RedissonClient redisson = mock(RedissonClient.class);
        when(redisson.getConfig()).thenReturn(config);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RedissonAutoConfigurationV4.class,
                        ScorpioCacheAutoConfiguration.class))
                .withBean(RedissonClient.class, () -> redisson)
                .withPropertyValues(
                        "spring.data.redis.host=127.0.0.1",
                        "spring.data.redis.port=6379",
                        "spring.data.redis.database=15")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(RedissonClient.class);
                    assertThat(context).hasSingleBean(CacheRegistry.class);
                    assertThat(context.getBean(RedissonClient.class)).isSameAs(redisson);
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
                    assertThat(context).doesNotHaveBean(RedissonClient.class);
                    assertThat(context).hasNotFailed();
                });
    }
}
