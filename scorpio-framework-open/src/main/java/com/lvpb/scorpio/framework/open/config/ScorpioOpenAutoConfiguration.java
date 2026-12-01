package com.lvpb.scorpio.framework.open.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.open.audit.OpenApiAuditEvent;
import com.lvpb.scorpio.framework.open.audit.OpenAuditPublisher;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyService;
import com.lvpb.scorpio.framework.open.idempotency.OpenIdempotencyAspect;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyResolver;
import com.lvpb.scorpio.framework.open.policy.OpenPolicySnapshot;
import com.lvpb.scorpio.framework.open.web.OpenApiFilter;
import com.lvpb.scorpio.framework.open.web.OpenApiRegistry;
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
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * open 模块自动装配（28 号规格——批 5 装配收口）
 *
 * <p><b>对外 SPI 清单</b>（§5.2 归属声明）：{@code OpenApiPolicyStore}
 * （S-Degrade——业务开放平台实现=动态治理全开，缺失=纯静态形态渐进式）。</p>
 *
 * <p><b>启动防线</b>（28 号 Q8 矩阵）：enabled=true 且 Redis 缺席 → 启动失败
 * （OPEN_REDIS_REQUIRED——防线无法 fail-closed 则拒绝启动）；mq 缺席 → WARN
 * 审计降级；严格策略加载（Store 行非法 fail-fast）。</p>
 *
 * <p><b>零端点纪律</b>（第三次执行）：两管理门面归 open，REST 归 system 封装。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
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
     * 声明登记表（@OpenApi 扫描收集 + 白名单第四级贡献——auth 经 ExcludePathContributor 收集）。
     *
     * @return 登记表
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenApiRegistry openApiRegistry() {
        return new OpenApiRegistry(properties, applicationContext);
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
     * Idempotency-Key 幂等服务（Q4——锁+快照回放 fail-closed）。
     *
     * @param redisson Redisson（启动防线保证在场）
     * @return 幂等服务
     */
    @Bean
    @ConditionalOnMissingBean
    public IdempotencyService idempotencyService(RedissonClient redisson) {
        return new IdempotencyService(redisson, properties.getIdempotency().getSnapshotTtl(),
                properties.getIdempotency().getLockWait());
    }

    /**
     * 幂等 AOP 切面（@OpenApi(idempotent=true) 方法包裹）。
     *
     * @param idempotencyService 幂等服务
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenIdempotencyAspect openIdempotencyAspect(IdempotencyService idempotencyService) {
        return new OpenIdempotencyAspect(idempotencyService);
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
     * 编排 Filter（序 HIGHEST+45——policy 40 后/protection body 缓存 100 前）。
     *
     * <p>方法级条件字符串形态（tenant 实测教训——配置类已加载态类字面量炸启动）。</p>
     *
     * @param registry         声明登记表
     * @param policyResolver    合成器
     * @param signatureService  验签内核（protection 复用）
     * @param signAppProvider   凭据 SPI（protection 复用）
     * @param rateLimitService  限流内核（protection 复用）
     * @param auditPublisher    审计发布器
     * @return Filter 注册器
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
    @ConditionalOnMissingBean(name = "scorpioOpenApiFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<OpenApiFilter> scorpioOpenApiFilter(
            OpenApiRegistry registry, OpenPolicyResolver policyResolver,
            com.lvpb.scorpio.framework.protection.sign.SignatureService signatureService,
            com.lvpb.scorpio.framework.protection.sign.SignAppProvider signAppProvider,
            com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService rateLimitService,
            OpenAuditPublisher auditPublisher) {
        OpenApiFilter filter = new OpenApiFilter(registry, policyResolver, signatureService,
                signAppProvider, rateLimitService, auditPublisher);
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
        // 防线：开放即要求 Redis（幂等/限流/nonce/快照全依赖——底座缺席 fail-fast）
        if (ObjectUtil.isNull(applicationContext.getBeanProvider(RedissonClient.class).getIfAvailable())) {
            throw new FrameworkException(OpenReason.OPEN_REDIS_REQUIRED);
        }
        OpenPolicySnapshot snapshot = applicationContext.getBean(OpenPolicySnapshot.class);
        snapshot.reloadStrict();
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
        OpenApiRegistry openApiRegistry = applicationContext.getBean(OpenApiRegistry.class);
        // @OpenApi 收集在 Registry 自身 afterSingletons 已做——白名单贡献由 auth 装配收集
        Object mqPresent = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.core.event.EventBus.class).getIfAvailable();
        log.info("[scorpio] open {} 已装配（防线: 验签+防重放+配额+身份租户 | 幂等: 锁+快照 TTL {} | "
                        + "审计: {}（自报注册 {} 条） | 动态策略: {} | @OpenApi 模式: {}）",
                VersionUtils.resolveRevision(ScorpioOpenAutoConfiguration.class),
                properties.getIdempotency().getSnapshotTtl(),
                ObjectUtil.isNotNull(mqPresent) ? "mq 事件+日志双轨" : "纯日志降级（mq 缺席 WARN）",
                registered,
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(
                        com.lvpb.scorpio.framework.open.policy.OpenApiPolicyStore.class).getIfAvailable())
                        ? "在场（Store SPI）" : "缺席（纯静态形态）",
                openApiRegistry.excludePaths().size());
    }
}
