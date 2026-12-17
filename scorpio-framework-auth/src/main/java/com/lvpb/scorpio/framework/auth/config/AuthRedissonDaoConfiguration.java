package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoForRedisson;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Redisson 会话存储（对齐官方
 * <a href="https://sa-token.com/up/integ-redis.html#5%E3%80%81%E9%9B%86%E6%88%90-Redisson">集成 Redisson · 方式一</a>）。
 *
 * <p>{@code sa-token-redisson} <b>不会</b>自动切换 Dao，须注册 {@link SaTokenDao}
 * 并安装到 {@link SaManager}。本配置排在 RedissonClient 装配之后。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@AutoConfiguration(afterName = {
        "org.redisson.spring.starter.RedissonAutoConfigurationV2",
        "org.redisson.spring.starter.RedissonAutoConfiguration"
})
@ConditionalOnClass({SaTokenDaoForRedisson.class, RedissonClient.class})
public class AuthRedissonDaoConfiguration {

    /**
     * 装配该 Bean。
     *
     * @param redissonClient Redisson客户端
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(SaTokenDao.class)
    public SaTokenDao saTokenDao(RedissonClient redissonClient) {
        log.info("[scorpio][auth] SaTokenDao → Redisson（官方方式一）");
        return new SaTokenDaoForRedisson(redissonClient);
    }

    /**
     * 强制把容器内 Redisson Dao 装进 SaManager（避免仍停留在内存 Dao）。
     *
     * @param saTokenDao Sa-Token 持久化
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({RedissonClient.class, SaTokenDao.class})
    public SmartInitializingSingleton scorpioAuthInstallRedissonSaTokenDao(SaTokenDao saTokenDao) {
        return () -> {
            if (saTokenDao instanceof SaTokenDaoForRedisson
                    || saTokenDao.getClass().getName().contains("SaTokenDaoForRedisson")) {
                SaManager.setSaTokenDao(saTokenDao);
                log.info("[scorpio][auth] SaManager.SaTokenDao → {}", saTokenDao.getClass().getSimpleName());
            }
        };
    }
}
