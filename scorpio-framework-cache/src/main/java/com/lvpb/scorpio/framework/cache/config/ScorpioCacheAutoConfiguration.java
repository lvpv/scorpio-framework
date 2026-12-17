package com.lvpb.scorpio.framework.cache.config;

import com.lvpb.scorpio.framework.cache.aop.ScorpioCacheAspect;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.cache.client.DefaultCacheClient;
import com.lvpb.scorpio.framework.cache.constant.CacheConstants;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinitionResolver;
import com.lvpb.scorpio.framework.cache.definition.CacheRegistry;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentityProvider;
import com.lvpb.scorpio.framework.cache.identity.DefaultCacheIdentityProvider;
import com.lvpb.scorpio.framework.cache.key.CacheKeyResolver;
import com.lvpb.scorpio.framework.cache.lock.SingleFlight;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.util.Objects;

/**
 * 缓存（受管注解 + 编程门面 + Redisson/本地）自动装配。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = CacheConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioCacheProperties.class)
public class ScorpioCacheAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioCacheProperties properties;

    /**
     * 应用编码（物理 key 第二段——配置优先，缺省 spring.application.name，
     * 双缺省 "scorpio"）。
     */
    @Value("${spring.application.name:scorpio}")
    private String springApplicationName;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioCacheAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                         @NonNull ScorpioCacheProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 应用编码解析（配置 > spring.application.name > "scorpio"）。
     *
     * @return 应用编码
     */
    @Bean("scorpioCacheApplicationCode")
    @ConditionalOnMissingBean(name = "scorpioCacheApplicationCode")
    public String applicationCode() {
        if (StringUtils.hasText(properties.getApplicationCode())) {
            return properties.getApplicationCode();
        }
        return StringUtils.hasText(springApplicationName) ? springApplicationName : "scorpio";
    }

    /**
     * 受管通道 mapper（缓存 JSON 契约独立构建——不随业务 mapper 演进漂移；
     * Jackson 3 java.time 内建支持无需 JSR310 模块）。
     *
     * @return Jackson 3 mapper
     */
    @Bean
    @ConditionalOnMissingBean(name = "scorpioCacheMapper")
    public ObjectMapper scorpioCacheMapper() {
        return JsonMapper.builder().build();
    }

    /**
     * 身份 SPI 默认实现（core 上下文直读，业务可 Bean 覆盖换源）。
     *
     * @return 身份提供者
     */
    @Bean
    @ConditionalOnMissingBean(CacheIdentityProvider.class)
    public CacheIdentityProvider cacheIdentityProvider() {
        return new DefaultCacheIdentityProvider();
    }

    /**
     * key 解析器（四段混合结构）。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public CacheKeyResolver cacheKeyResolver() {
        return new CacheKeyResolver();
    }

    /**
     * 注册表枢纽（定义注册 fail-fast + 运行时句柄 + 计数——底座缺席降级形态内聚）。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @param scorpioCacheMapper           受管通道 mapper
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public CacheRegistry cacheRegistry(ObjectProvider<RedissonClient> redissonProvider,
                                       ObjectMapper scorpioCacheMapper) {
        return new CacheRegistry(redissonProvider.getIfAvailable(),
                applicationContext.getBean("scorpioCacheApplicationCode", String.class),
                scorpioCacheMapper);
    }

    /**
     * 击穿互斥（RLock watchdog 纪律 / 本地锁降级——机制契约见 SingleFlight）。
     *
     * @param redissonProvider Redisson Provider（可空）
     * @return 单飞器
     */
    @Bean
    @ConditionalOnMissingBean
    public SingleFlight singleFlight(ObjectProvider<RedissonClient> redissonProvider) {
        return new SingleFlight(redissonProvider.getIfAvailable());
    }

    /**
     * 受管缓存切面（注解通道内核——与门面共享 Registry/Resolver/SingleFlight）。
     *
     * @param registry     注册表
     * @param identity     身份 SPI
     * @param keyResolver  key 解析器
     * @param singleFlight 单飞器
     * @param definitionResolver 注解缓存定义合成
     * @param appCode      应用编码（锁键结构前缀同源）
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public ScorpioCacheAspect scorpioCacheAspect(CacheRegistry registry, CacheIdentityProvider identity,
                                                  CacheKeyResolver keyResolver, SingleFlight singleFlight,
                                                  CacheDefinitionResolver definitionResolver,
                                                  @Qualifier("scorpioCacheApplicationCode") String appCode) {
        return new ScorpioCacheAspect(registry, identity, keyResolver, singleFlight, definitionResolver, appCode);
    }

    /**
     * 缓存定义合成器（切面运行期与启动 Registrar 预注册共用）。
     *
     * @return 合成器
     */
    @Bean
    @ConditionalOnMissingBean
    public CacheDefinitionResolver cacheDefinitionResolver() {
        return new CacheDefinitionResolver();
    }

    /**
     * 编程门面（受管 + KV 双通道——下游 protection/websocket 与复杂场景业务通道）。
     *
     * @param registry         注册表
     * @param identity         身份 SPI
     * @param keyResolver      key 解析器
     * @param singleFlight     单飞器
     * @param redissonProvider Redisson Provider（可空——KV 通道缺席时明确拒绝）
     * @param appCode          应用编码
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean(CacheClient.class)
    public CacheClient cacheClient(CacheRegistry registry, CacheIdentityProvider identity,
                                  CacheKeyResolver keyResolver, SingleFlight singleFlight,
                                  ObjectProvider<RedissonClient> redissonProvider,
                                  @Qualifier("scorpioCacheApplicationCode") String appCode) {
        return new DefaultCacheClient(registry, identity, keyResolver, singleFlight,
                redissonProvider.getIfAvailable(), appCode);
    }

    /**
     * 启动自知：Redis 拓扑模式 + 注册缓存数 + 底座形态暴露（异常态启动期明示）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        RedissonClient redisson = applicationContext.getBeanProvider(RedissonClient.class).getIfAvailable();
        CacheRegistry registry = applicationContext.getBean(CacheRegistry.class);
        int preRegistered = preRegisterDefinitions();
        if (Objects.isNull(redisson)) {
            log.warn("[scorpio][cache] RedissonClient 缺席——REDIS/MULTI 按 fail-open 穿透，"
                    + "多实例本地缓存可能不一致；需要 Redis 时请引入 redisson 并配置 spring.data.redis");
        }
        log.info("[scorpio] cache 已装配（Redis 底座: {} | 应用编码: {} | 启动预注册缓存定义: {} 个）",
                describeTopology(redisson),
                applicationContext.getBean("scorpioCacheApplicationCode", String.class),
                preRegistered);
    }

    /**
     * 启动期全量预注册。
     *
     * <p>遍历全部 bean 定义类型，对声明了类级 @ScorpioCacheConfig 的类扫描其 public
     * 方法上的三注解，按定义合成器预注册（valueType=方法返回泛型——启动即可见）；
     * 合成失败（拼错 cacheName/无类声明）启动期 fail-fast。切面运行期幂等注册为兜底（双重保险）。</p>
     *
     * @return 预注册成功数
     */
    private int preRegisterDefinitions() {
        CacheDefinitionResolver resolver = applicationContext.getBean(CacheDefinitionResolver.class);
        CacheRegistry registry = applicationContext.getBean(CacheRegistry.class);
        int count = 0;
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Class<?> type = safeBeanType(beanName);
            if (Objects.isNull(type) || resolver.classConfigs(type).isEmpty()) {
                continue;
            }
            for (java.lang.reflect.Method method : type.getMethods()) {
                try {
                    var annotations = resolver.methodAnnotations(method);
                    if (Objects.isNull(annotations.cacheable())
                            && Objects.isNull(annotations.put())
                            && annotations.evicts().isEmpty()) {
                        continue;
                    }
                    count += registerMethodDefinitions(resolver, registry, method, type, annotations);
                } catch (FrameworkException e) {
                    // 启动 fail-fast：拼错/冲突在装配期暴露（不静默）
                    throw new IllegalStateException("缓存定义预注册失败: bean=" + beanName
                            + " method=" + method.getName() + " -> " + e.getMessage(), e);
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

    private int registerMethodDefinitions(CacheDefinitionResolver resolver, CacheRegistry registry,
                                          java.lang.reflect.Method method, Class<?> type,
                                          CacheDefinitionResolver.MethodAnnotations annotations) {
        int count = 0;
        if (Objects.nonNull(annotations.cacheable())) {
            registry.register(resolver.resolve(method, type, annotations.cacheable().cacheName(),
                    annotations.cacheable().scope(), annotations.cacheable().sync()));
            count++;
        }
        if (Objects.nonNull(annotations.put())) {
            registry.register(resolver.resolve(method, type, annotations.put().cacheName(), null, null));
            count++;
        }
        for (var evict : annotations.evicts()) {
            registry.register(resolver.resolve(method, type, evict.cacheName(), null, null));
            count++;
        }
        return count;
    }

    private String describeTopology(@Nullable RedissonClient redisson) {
        if (Objects.isNull(redisson)) {
            return "缺席（LOCAL 模式可用，REDIS/MULTI 将按 fail-open 穿透，KV 直通明确拒绝）";
        }
        org.redisson.config.Config config = redisson.getConfig();
        // 模式探测用 Config 公开三布尔（地址详情 getter 为 protected）
        if (config.isSingleConfig()) {
            return "SINGLE（单机）";
        }
        if (config.isSentinelConfig()) {
            return "SENTINEL（哨兵）";
        }
        if (config.isClusterConfig()) {
            return "CLUSTER（集群）";
        }
        return "未知拓扑（三探测均非）";
    }
}