package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.dao.SaTokenDao;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 会话存储（对齐官方
 * <a href="https://sa-token.com/up/integ-redis.html#5%E3%80%81%E9%9B%86%E6%88%90-Redisson">集成 Redisson · 方式一</a>）。
 *
 * <p>{@code sa-token-redisson} <b>不会</b>自动切换 Dao，须注册 {@link SaTokenDao}；
 * 本配置在「classpath 有插件 + 容器已有 {@code RedissonClient}」时代注册，避免业务重复手写。
 * 若改用 {@code sa-token-redisson-spring-boot-starter}（官方方式二），会自行装配 Dao，
 * 本 Bean 因 {@code @ConditionalOnMissingBean} 不冲突。</p>
 *
 * <p>条件用类名字符串，避免无 Redisson 插件时 {@code @Import} 本类触发缺类加载失败。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = {
        "cn.dev33.satoken.dao.SaTokenDaoForRedisson",
        "org.redisson.api.RedissonClient"
})
@ConditionalOnBean(type = "org.redisson.api.RedissonClient")
public class AuthRedissonDaoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SaTokenDao.class)
    public SaTokenDao saTokenDao(org.redisson.api.RedissonClient redissonClient) {
        log.info("[scorpio][auth] SaTokenDao → Redisson（官方方式一）");
        return new cn.dev33.satoken.dao.SaTokenDaoForRedisson(redissonClient);
    }
}
