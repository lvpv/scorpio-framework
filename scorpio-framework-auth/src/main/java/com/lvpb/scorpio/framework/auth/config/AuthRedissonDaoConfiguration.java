package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.dao.SaTokenDao;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Redisson 会话存储（对齐官方
 * <a href="https://sa-token.com/up/integ-redis.html#5%E3%80%81%E9%9B%86%E6%88%90-Redisson">集成 Redisson · 方式一</a>）。
 *
 * <p>{@code sa-token-redisson} <b>不会</b>自动切换 Dao，须注册 {@link SaTokenDao}。
 * 本配置必须排在 RedissonClient 装配之后：类级 {@code @ConditionalOnBean(RedissonClient)}
 * 会在 Redisson 尚未注册时把整类跳过，导致会话退回内存、进程重启丢登录态。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@AutoConfiguration(afterName = {
        "org.redisson.spring.starter.RedissonAutoConfigurationV2",
        "org.redisson.spring.starter.RedissonAutoConfiguration"
})
@ConditionalOnClass(name = {
        "cn.dev33.satoken.dao.SaTokenDaoForRedisson",
        "org.redisson.api.RedissonClient"
})
public class AuthRedissonDaoConfiguration {

    @Bean
    @ConditionalOnBean(type = "org.redisson.api.RedissonClient")
    @ConditionalOnMissingBean(SaTokenDao.class)
    public SaTokenDao saTokenDao(org.redisson.api.RedissonClient redissonClient) {
        log.info("[scorpio][auth] SaTokenDao → Redisson（官方方式一）");
        return new cn.dev33.satoken.dao.SaTokenDaoForRedisson(redissonClient);
    }
}
