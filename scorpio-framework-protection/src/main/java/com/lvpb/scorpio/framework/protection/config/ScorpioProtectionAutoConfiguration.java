package com.lvpb.scorpio.framework.protection.config;

import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.protection.idempotent.IdempotentAspect;
import com.lvpb.scorpio.framework.protection.idempotent.IdempotentStrategyHandlerFactory;
import com.lvpb.scorpio.framework.protection.idempotent.IdempotentTokenService;
import com.lvpb.scorpio.framework.protection.key.ProtectionKeyResolver;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;
import java.util.Objects;

/**
 * 幂等/限流/签名/互斥等防护自动装配。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = ProtectionConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioProtectionProperties.class)
public class ScorpioProtectionAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioProtectionProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioProtectionAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                              @NonNull ScorpioProtectionProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * key 共享内核（四注解共用——SpEL 预置变量/规范化序列化/身份段/摘要）。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public ProtectionKeyResolver protectionKeyResolver() {
        return new ProtectionKeyResolver();
    }

    // ==================== 幂等域 ====================

    /**
     * 幂等 Token 门面（Lua 原子消费——底座缺席时 Token 域整体不可用，
     * generate/consume 拒 503）。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @return Token 门面
     */
    @Bean
    @ConditionalOnMissingBean
    public IdempotentTokenService idempotentTokenService(
            org.springframework.beans.factory.ObjectProvider<RedissonClient> redissonProvider) {
        return new IdempotentTokenService(redissonProvider.getIfAvailable(), properties);
    }

    /**
     * 幂等策略工厂（穷举 fail-fast——启动期暴露装配缺失）。
     *
     * @param redissonProvider Redisson Provider
     * @param tokenService     Token 门面
     * @param cacheClient      cache 门面（KV 直通）
     * @return 工厂
     */
    @Bean
    @ConditionalOnMissingBean
    public IdempotentStrategyHandlerFactory idempotentStrategyHandlerFactory(
            org.springframework.beans.factory.ObjectProvider<RedissonClient> redissonProvider,
            IdempotentTokenService tokenService, com.lvpb.scorpio.framework.cache.client.CacheClient cacheClient) {
        return new IdempotentStrategyHandlerFactory(cacheClient,
                redissonProvider.getIfAvailable(), tokenService, properties);
    }

    /**
     * 幂等切面（序 -100——限流 -200 之后）。
     *
     * @param keyResolver     key 共享内核
     * @param handlerFactory  策略工厂
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public IdempotentAspect idempotentAspect(ProtectionKeyResolver keyResolver,
                                             IdempotentStrategyHandlerFactory handlerFactory) {
        return new IdempotentAspect(keyResolver, handlerFactory);
    }

    // ==================== 限流域 ====================

    /**
     * 限流门面（fail-closed——底座缺席时 tryAcquire 拒 503）。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @return 限流门面
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService rateLimitService(
            org.springframework.beans.factory.ObjectProvider<RedissonClient> redissonProvider) {
        return new com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService(
                redissonProvider.getIfAvailable());
    }

    /**
     * 限流切面（序 -200 最外——过载保护先于一切）。
     *
     * <p>policy 接线：表值 QPS 优先于注解——source Provider 可空，
     * policy 缺席时判 null 走注解参数原语义。</p>
     *
     * @param rateLimitService     限流门面
     * @param keyResolver          key 共享内核
     * @param policySourceProvider 策略限流取值 Provider（可空）
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.protection.ratelimit.RateLimitAspect rateLimitAspect(
            com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService rateLimitService,
            ProtectionKeyResolver keyResolver,
            org.springframework.beans.factory.ObjectProvider<com.lvpb.scorpio.framework.protection.ratelimit.PolicyRateLimitSource> policySourceProvider) {
        return new com.lvpb.scorpio.framework.protection.ratelimit.RateLimitAspect(
                rateLimitService, keyResolver, policySourceProvider.getIfAvailable());
    }

    // ==================== 锁域 ====================

    /**
     * 锁门面（Redis 缺席降级本地 ReentrantLock——单实例语义完整）。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @return 锁门面
     */
    @Bean
    @ConditionalOnMissingBean(com.lvpb.scorpio.framework.protection.lock.LockManager.class)
    public com.lvpb.scorpio.framework.protection.lock.LockManager lockManager(
            org.springframework.beans.factory.ObjectProvider<RedissonClient> redissonProvider) {
        return new com.lvpb.scorpio.framework.protection.lock.DefaultLockManager(
                redissonProvider.getIfAvailable());
    }

    /**
     * 业务锁切面（序 -100 同幂等层——watchdog 纪律 + 慢锁告警）。
     *
     * @param lockManager 锁门面
     * @param keyResolver key 共享内核
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.protection.lock.LockAspect lockAspect(
            com.lvpb.scorpio.framework.protection.lock.LockManager lockManager,
            ProtectionKeyResolver keyResolver) {
        return new com.lvpb.scorpio.framework.protection.lock.LockAspect(lockManager, keyResolver);
    }

    /**
     * 熔断管理器。没有 Redis 时使用进程内状态。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @return 熔断管理器
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.protection.circuitbreaker.CircuitBreakerManager circuitBreakerManager(
            org.springframework.beans.factory.ObjectProvider<RedissonClient> redissonProvider) {
        return new com.lvpb.scorpio.framework.protection.circuitbreaker.CircuitBreakerManager(
                redissonProvider.getIfAvailable(),
                properties.getCircuitBreaker().getFailureThreshold(),
                properties.getCircuitBreaker().getOpenDuration());
    }

    // ==================== 签名域 ====================

    /**
     * 凭据 SPI 默认实现（配置面——业务可覆盖 Bean 换 DB 加载）。
     *
     * @return 凭据 Provider
     */
    @Bean
    @ConditionalOnMissingBean(com.lvpb.scorpio.framework.protection.sign.SignAppProvider.class)
    public com.lvpb.scorpio.framework.protection.sign.SignAppProvider signAppProvider() {
        return new com.lvpb.scorpio.framework.protection.sign.ConfigSignAppProvider(properties);
    }

    /**
     * 验签内核（三防线 + 身份链注入——材料化门面，openapi/outbound 可编程消费）。
     *
     * @param appProvider 凭据 SPI
     * @param cacheClient cache 门面（nonce SETNX）
     * @return 验签内核
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.protection.sign.SignatureService signatureService(
            com.lvpb.scorpio.framework.protection.sign.SignAppProvider appProvider,
            com.lvpb.scorpio.framework.cache.client.CacheClient cacheClient) {
        return new com.lvpb.scorpio.framework.protection.sign.SignatureService(
                appProvider, cacheClient, properties);
    }

    /**
     * 签名 Interceptor 挂载器（WebMvcConfigurer——path 域 + @Signature 注解
     * 双通道汇合；仅 web 环境注册）。
     *
     * @param signatureService 验签内核
     * @return Configurer
     */
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnClass(
            name = "org.springframework.web.servlet.config.annotation.WebMvcConfigurer")
    @ConditionalOnMissingBean(name = "scorpioSignatureConfigurer")
    public org.springframework.web.servlet.config.annotation.WebMvcConfigurer scorpioSignatureConfigurer(
            com.lvpb.scorpio.framework.protection.sign.SignatureService signatureService) {
        return new org.springframework.web.servlet.config.annotation.WebMvcConfigurer() {
            /**
             * 把签名拦截器挂到全部路径。
             *
             * @param registry 拦截器注册表
             */
            @Override
            public void addInterceptors(
                    org.springframework.web.servlet.config.annotation.@org.jspecify.annotations.NonNull
                    InterceptorRegistry registry) {
                registry.addInterceptor(new com.lvpb.scorpio.framework.protection.sign.SignatureInterceptor(
                        signatureService, properties)).addPathPatterns("/**");
            }
        };
    }

    /**
     * body 缓存 Filter（签名验签需 body 摘要——流只能读一次，Interceptor 读前缓存）。
     *
     * @return FilterRegistrationBean
     */
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnClass(
            name = "org.springframework.web.util.ContentCachingRequestWrapper")
    @ConditionalOnMissingBean(name = "scorpioSignatureBodyCacheFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<jakarta.servlet.Filter>
    scorpioSignatureBodyCacheFilter() {
        org.springframework.boot.web.servlet.FilterRegistrationBean<jakarta.servlet.Filter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>();
        registration.setFilter((request, response, chain) -> {
            jakarta.servlet.ServletRequest wrapped =
                    new org.springframework.web.util.ContentCachingRequestWrapper(
                            (jakarta.servlet.http.HttpServletRequest) request,
                            1024 * 1024);
            chain.doFilter(wrapped, response);
        });
        registration.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 100);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * 启动自知：底座在场态 + 签名域 + Token 端点态（五域入册后随批扩展计数）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        RedissonClient redisson = applicationContext.getBeanProvider(RedissonClient.class).getIfAvailable();
        int preRegistered = preRegisterAnnotations();
        boolean policyWired = Objects.nonNull(applicationContext.getBeanProvider(
                        com.lvpb.scorpio.framework.protection.ratelimit.PolicyRateLimitSource.class).getIfAvailable());
                if (Objects.isNull(redisson)) {
            log.warn("[scorpio][protection] RedissonClient 缺席——分布式锁降级本地，多实例下锁无效；签名/限流缺 Redis 将 fail-closed");
        }
        if (!properties.getSign().getPaths().isEmpty()
                && (Objects.isNull(properties.getSign().getApps()) || properties.getSign().getApps().isEmpty())) {
            log.warn("[scorpio][protection] 签名 paths 非空但 apps 为空——验签将运行期 401，请配置 scorpio.protection.sign.apps 或提供 SignAppProvider");
        }
log.info("[scorpio] protection 已装配（Redis 底座: {} | 签名域路径: {} 条{} | "
                        + "幂等锁等待: {} | 预注册防护方法: {} 个 | policy 接线: {}）",
                Objects.nonNull(redisson)
                        ? "在场（经 cache）" : "缺席（锁降级本地，签名/限流 fail-closed 拒绝）",
                properties.getSign().getPaths().size(),
                properties.getSign().getPaths().isEmpty() ? "（默认不启用——opt-in）" : "",
                properties.getIdempotent().getLockWaitTime(),
                preRegistered,
                policyWired ? "限流表值优先" : "缺席（注解参数独立运行）");
    }

    /**
     * 启动期全量预注册（SpEL 拼错启动 fail-fast 的最终防线）。
     *
     * <p>遍历全部 bean 定义类型，对含 @Idempotent/@RateLimit/@Lock 的 public
     * 方法执行 key 解析——SpEL 语法错/引用错在装配期暴露（运行期放行零容忍）。注解生效方法数只统计不去重
     * （多注解叠加各计一次）。</p>
     *
     * @return 含防护注解的方法数
     */
    private int preRegisterAnnotations() {
        ProtectionKeyResolver resolver = applicationContext.getBean(ProtectionKeyResolver.class);
        int count = 0;
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Class<?> type = safeBeanType(beanName);
            if (Objects.isNull(type)) {
                continue;
            }
            for (java.lang.reflect.Method method : type.getMethods()) {
                com.lvpb.scorpio.framework.protection.annotation.Idempotent idempotent =
                        org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                                method, com.lvpb.scorpio.framework.protection.annotation.Idempotent.class);
                com.lvpb.scorpio.framework.protection.annotation.RateLimit rateLimit =
                        org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                                method, com.lvpb.scorpio.framework.protection.annotation.RateLimit.class);
                com.lvpb.scorpio.framework.protection.annotation.Lock lock =
                        org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                                method, com.lvpb.scorpio.framework.protection.annotation.Lock.class);
                try {
                    if (Objects.nonNull(idempotent)) {
                        resolver.resolveIdempotent(idempotent.scope(), method,
                                new Object[0], idempotent.key());
                        count++;
                    }
                    if (Objects.nonNull(rateLimit)) {
                        if (StringUtils.hasText(rateLimit.key())) {
                            resolver.evaluateSpel(rateLimit.key(), method, new Object[0]);
                        }
                        count++;
                    }
                    if (Objects.nonNull(lock) && (StringUtils.hasText(lock.key()))) {
                        resolver.evaluateSpel(lock.key(), method, new Object[0]);
                        count++;
                    }
                } catch (Exception e) {
                    throw new IllegalStateException("防护注解预注册失败: bean=" + beanName
                            + " method=" + method.getName() + " —— 请检查 SpEL 表达式（启动期 fail-fast，"
                            + "不静默串台）: " + e.getMessage(), e);
                }
            }
        }
        return count;
    }

    private Class<?> safeBeanType(String beanName) {
        try {
            return applicationContext.getType(beanName);
        } catch (Exception e) {
            return null;
        }
    }
}