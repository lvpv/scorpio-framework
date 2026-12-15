package com.lvpb.scorpio.framework.open.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.audit.OpenApiAuditEvent;
import com.lvpb.scorpio.framework.open.audit.OpenAuditPublisher;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyService;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyOverride;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyResolver;
import com.lvpb.scorpio.framework.open.policy.OpenPolicySnapshot;
import com.lvpb.scorpio.framework.open.web.OpenApiFilter;
import com.lvpb.scorpio.framework.open.web.OpenApiRegistry;
import com.lvpb.scorpio.framework.open.web.OpenWhitelistPublisher;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * open 模块自动装配（28 号规格——批 5 装配收口）
 *
 * <p><b>对外 SPI 清单</b>（§5.2 归属声明）：{@code OpenApiPolicyStore}
 * （S-Degrade——业务开放平台实现=动态治理全开，缺失=纯静态形态渐进式）。</p>
 *
 * <p><b>启动防线</b>：登记的开放路由里只要有验签、限流或幂等，Redis 缺席即
 * {@code OPEN_REDIS_REQUIRED}。全部为 sign=false 且 rateLimit=false 且 idempotent=false
 * 时允许无 Redis。mq 缺席时审计降级日志；策略行非法 fail-fast。</p>
 *
 * <p><b>零端点纪律</b>（第三次执行）：两管理门面归 open，REST 归 system 封装。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = OpenConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOpenProperties.class)
public class ScorpioOpenAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioOpenProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioOpenAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                          @NonNull ScorpioOpenProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 声明登记表。免登录发布口在 auth 在场时另有条件装配，这里只按类型收集。
     *
     * @param publishers 免登录发布口（无 auth 时为空）
     * @return 登记表
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenApiRegistry openApiRegistry(ObjectProvider<OpenWhitelistPublisher> publishers) {
        return new OpenApiRegistry(properties, applicationContext, publishers);
    }

    /**
     * 动态策略快照（Store S-Degrade 可空——纯静态形态恒空集）。
     *
     * @param storeProvider    Store Provider
     * @param redissonProvider Redisson Provider（可空——广播降级校准兜底）
     * @return 快照
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public OpenPolicySnapshot openPolicySnapshot(
            ObjectProvider<com.lvpb.scorpio.framework.open.policy.OpenApiPolicyStore> storeProvider,
            ObjectProvider<RedissonClient> redissonProvider) {
        return new OpenPolicySnapshot(storeProvider, redissonProvider,
                properties.getPolicy().getRefreshInterval());
    }

    /**
     * 行为裁决合成器（三裁决序：动态&gt;注解&gt;路径）。
     *
     * @param snapshot 快照
     * @return 合成器
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenPolicyResolver openPolicyResolver(OpenPolicySnapshot snapshot) {
        return new OpenPolicyResolver(snapshot);
    }

    /**
     * Idempotency-Key 幂等服务（调用时才取 Redisson——匿名路由不必有客户端）。
     *
     * @param redissonProvider Redisson Provider
     * @return 幂等服务
     */
    @Bean
    @ConditionalOnMissingBean
    public IdempotencyService idempotencyService(ObjectProvider<RedissonClient> redissonProvider) {
        return new IdempotencyService(redissonProvider, properties.getIdempotency().getSnapshotTtl(),
                properties.getIdempotency().getLockWait());
    }

    /**
     * 审计发布器（mq 可靠事件 + slf4j 双轨——观测件 fail-open）。
     *
     * @param eventBusProvider EventBus Provider（可空——mq 缺席降级纯日志）
     * @return 发布器
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenAuditPublisher openAuditPublisher(
            ObjectProvider<com.lvpb.scorpio.framework.core.event.EventBus> eventBusProvider) {
        return new OpenAuditPublisher(eventBusProvider);
    }

    /**
     * 编排 Filter（身份 Filter 之后，见 {@link OpenConstants#FILTER_ORDER}）。
     *
     * @param registry            声明登记表
     * @param policyResolver      合成器
     * @param signatureService    验签内核
     * @param rateLimitService    限流（懒取）
     * @param idempotencyService  幂等（懒取）
     * @param auditPublisher      审计发布器
     * @return Filter 注册器
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
    @ConditionalOnMissingBean(name = "scorpioOpenApiFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<OpenApiFilter> scorpioOpenApiFilter(
            OpenApiRegistry registry, OpenPolicyResolver policyResolver,
            com.lvpb.scorpio.framework.protection.sign.SignatureService signatureService,
            ObjectProvider<com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService> rateLimitService,
            ObjectProvider<IdempotencyService> idempotencyService,
            OpenAuditPublisher auditPublisher) {
        OpenApiFilter filter = new OpenApiFilter(registry, policyResolver, signatureService,
                rateLimitService, idempotencyService, auditPublisher);
        org.springframework.boot.web.servlet.FilterRegistrationBean<OpenApiFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setOrder(OpenConstants.FILTER_ORDER);
        registration.setName("scorpioOpenApiFilter");
        return registration;
    }

    /**
     * 启动收口：Redis 底座防线（Q8）→ 策略严格加载 → 校准启动 → 审计事件自报注册 → 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        OpenApiRegistry openApiRegistry = applicationContext.getBean(OpenApiRegistry.class);
        openApiRegistry.collect();
        OpenPolicySnapshot snapshot = applicationContext.getBean(OpenPolicySnapshot.class);
        snapshot.reloadStrict();
        if (redisRequired(openApiRegistry, snapshot)
                && ObjectUtil.isNull(applicationContext.getBeanProvider(RedissonClient.class).getIfAvailable())) {
            throw new FrameworkException(OpenReason.OPEN_REDIS_REQUIRED);
        }
        snapshot.startCalibration();
        // 审计事件自报注册（mq optional——按类名探测，避免缺席时 CNFE）
        int registered = 0;
        if (org.springframework.util.ClassUtils.isPresent(
                "com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry",
                getClass().getClassLoader())) {
            try {
                Class<?> registryType = Class.forName(
                        "com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry");
                Object registry = applicationContext.getBeanProvider(registryType).getIfAvailable();
                if (ObjectUtil.isNotNull(registry)) {
                    java.lang.reflect.Method register = registryType.getMethod(
                            "register", String.class, Class.class);
                    registered = (int) register.invoke(registry,
                            com.lvpb.scorpio.framework.core.event.DomainEventRegistry
                                    .resolveEventType(OpenApiAuditEvent.class),
                            OpenApiAuditEvent.class);
                }
            } catch (ReflectiveOperationException ignored) {
                // mq 缺席或注册失败：审计降级纯日志
            }
        }
        Object mqPresent = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.core.event.EventBus.class).getIfAvailable();
        log.info("[scorpio] open 已装配（防线: 验签+防重放+配额+身份 | 幂等: HTTP 快照 TTL {} | "
                        + "审计: {}（自报注册 {} 条） | 动态策略: {} | Redis: {}）",
                properties.getIdempotency().getSnapshotTtl(),
                ObjectUtil.isNotNull(mqPresent) ? "mq 事件+日志双轨" : "纯日志降级（mq 缺席 WARN）",
                registered,
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(
                        com.lvpb.scorpio.framework.open.policy.OpenApiPolicyStore.class).getIfAvailable())
                        ? "在场（Store SPI）" : "缺席（纯静态形态）",
                redisRequired(openApiRegistry, snapshot) ? "必需" : "匿名路由可缺席");
    }

    /**
     * 注解/配置路径基线，或动态覆盖把验签、限流、幂等打开时，启动必须有 Redis。
     */
    private static boolean redisRequired(OpenApiRegistry registry, OpenPolicySnapshot snapshot) {
        if (registry.requiresRedis()) {
            return true;
        }
        for (OpenPolicyOverride override : snapshot.current()) {
            if (Boolean.TRUE.equals(override.sign())
                    || Boolean.TRUE.equals(override.rateLimit())
                    || Boolean.TRUE.equals(override.idempotent())) {
                return true;
            }
        }
        return false;
    }
}
