package com.lvpb.scorpio.framework.outbound.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEventRegistry;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditEvent;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditPublisher;
import com.lvpb.scorpio.framework.outbound.client.OkHttpSecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.policy.OutboundPolicyResolver;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistSnapshot;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistStore;
import com.lvpb.scorpio.framework.outbound.policy.YmlOutboundWhitelistStore;
import com.lvpb.scorpio.framework.outbound.resilience.OutboundResilienceGuard;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneDefinition;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry;
import com.lvpb.scorpio.framework.outbound.signer.ConfigOutboundSecretProvider;
import com.lvpb.scorpio.framework.outbound.signer.HmacSha256OutboundSigner;
import com.lvpb.scorpio.framework.outbound.signer.OutboundRequestSigner;
import com.lvpb.scorpio.framework.outbound.signer.OutboundSecretProvider;
import com.lvpb.scorpio.framework.protection.circuitbreaker.CircuitBreakerManager;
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
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.HashSet;
import java.util.List;

/**
 * outbound 自动装配。
 *
 * <p>profile=strict（缺省）或 platform 时，yml rules 或 {@link OutboundWhitelistStore}
 * 至少要有一个，否则 {@link #afterSingletonsInstantiated()} 失败。profile=public
 * 不需要策略源。熔断管理器缺席时护栏按本地放行。FPC1 解密失败不再按明文放行。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = OutboundConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOutboundProperties.class)
public class ScorpioOutboundAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioOutboundProperties properties;

    /**
     * @param applicationContext 上下文
     * @param properties         配置
     */
    public ScorpioOutboundAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                             @NonNull ScorpioOutboundProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 场景注册表。
     *
     * @param businessDefinitions 业务场景
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundSceneRegistry outboundSceneRegistry(
            ObjectProvider<OutboundSceneDefinition> businessDefinitions) {
        return new OutboundSceneRegistry(businessDefinitions.orderedStream().toList());
    }

    /**
     * yml 规则非空且没有其它 Store 时注册内存策略源。
     *
     * @return yml Store
     */
    @Bean
    @ConditionalOnMissingBean(OutboundWhitelistStore.class)
    @Conditional(OutboundRulesPresentCondition.class)
    public OutboundWhitelistStore ymlOutboundWhitelistStore() {
        return new YmlOutboundWhitelistStore(properties.getRules());
    }

    /**
     * 白名单快照。
     *
     * @param storeProvider    Store
     * @param redissonProvider Redisson，可缺席
     * @return 快照
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public OutboundWhitelistSnapshot outboundWhitelistSnapshot(
            ObjectProvider<OutboundWhitelistStore> storeProvider,
            ObjectProvider<RedissonClient> redissonProvider) {
        return new OutboundWhitelistSnapshot(storeProvider, redissonProvider,
                properties.getSnapshot().getRefreshInterval());
    }

    /**
     * 放行裁决器。
     *
     * @param snapshot      快照
     * @param sceneRegistry 场景
     * @return 裁决器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundPolicyResolver outboundPolicyResolver(
            OutboundWhitelistSnapshot snapshot, OutboundSceneRegistry sceneRegistry) {
        return new OutboundPolicyResolver(snapshot, properties, sceneRegistry);
    }

    /**
     * 韧性护栏。熔断 Bean 缺席时不熔断（bulkhead 仍在）。
     *
     * @param redissonProvider      Redisson
     * @param circuitBreakerManager 熔断，可缺席
     * @return 护栏
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundResilienceGuard outboundResilienceGuard(
            ObjectProvider<RedissonClient> redissonProvider,
            ObjectProvider<CircuitBreakerManager> circuitBreakerManager) {
        return new OutboundResilienceGuard(redissonProvider.getIfAvailable(),
                circuitBreakerManager.getIfAvailable(), properties.getBulkhead().getMaxConcurrent());
    }

    /**
     * 配置面密钥。FPC1 解密失败或 crypto 缺席时拒发。
     *
     * @param fpc1Provider 解密服务，可缺席
     * @return 密钥面
     */
    @Bean
    @ConditionalOnMissingBean(OutboundSecretProvider.class)
    public OutboundSecretProvider configOutboundSecretProvider(
            ObjectProvider<com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService> fpc1Provider) {
        return new ConfigOutboundSecretProvider(properties.getSigner().getSecrets(),
                fpc1Provider.getIfAvailable(), properties.getSigner().getAppId());
    }

    /**
     * HMAC 签名器。
     *
     * @param secretProvider 密钥
     * @return 签名器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundRequestSigner hmacSha256OutboundSigner(OutboundSecretProvider secretProvider) {
        return new HmacSha256OutboundSigner(new HashSet<>(properties.getSignedScenes()));
    }

    /**
     * 审计发布器。
     *
     * @param eventBusProvider EventBus，可缺席
     * @return 发布器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundAuditPublisher outboundAuditPublisher(
            ObjectProvider<com.lvpb.scorpio.framework.core.event.EventBus> eventBusProvider) {
        return new OutboundAuditPublisher(eventBusProvider, properties);
    }

    /**
     * 受控出站客户端。
     *
     * @param sceneRegistry   场景
     * @param policyResolver  裁决
     * @param resilienceGuard 护栏
     * @param signersProvider 签名器
     * @param secretProvider  密钥
     * @param auditPublisher  审计
     * @return 客户端
     */
    @Bean
    @ConditionalOnClass(name = "okhttp3.OkHttpClient")
    @ConditionalOnMissingBean(SecureOutboundClient.class)
    public SecureOutboundClient secureOutboundClient(
            OutboundSceneRegistry sceneRegistry, OutboundPolicyResolver policyResolver,
            OutboundResilienceGuard resilienceGuard,
            ObjectProvider<OutboundRequestSigner> signersProvider,
            ObjectProvider<OutboundSecretProvider> secretProvider,
            OutboundAuditPublisher auditPublisher) {
        return new OkHttpSecureOutboundClient(properties, sceneRegistry, policyResolver,
                resilienceGuard, signersProvider.orderedStream().toList(),
                secretProvider.getIfAvailable(), auditPublisher);
    }

    /**
     * strict/platform 必须已有策略源，然后严格加载快照。
     */
    @Override
    public void afterSingletonsInstantiated() {
        OutboundProfile profile = properties.getProfile() == null
                ? OutboundProfile.STRICT : properties.getProfile();
        OutboundWhitelistStore store = applicationContext.getBeanProvider(OutboundWhitelistStore.class)
                .getIfAvailable();
        if (profile != OutboundProfile.PUBLIC && store == null) {
            throw new FrameworkException(OutboundReason.OUTBOUND_STORE_REQUIRED);
        }
        boolean ymlRules = properties.getRules() != null && !properties.getRules().isEmpty();
        if (ymlRules && store != null && !(store instanceof YmlOutboundWhitelistStore)) {
            log.warn("[scorpio][outbound] 已有 OutboundWhitelistStore，yml rules 未并入: {}",
                    store.getClass().getName());
        }
        OutboundWhitelistSnapshot snapshot = applicationContext.getBean(OutboundWhitelistSnapshot.class);
        snapshot.reloadStrict();
        snapshot.startCalibration();
        int registered = registerAuditEvent();
        Object mqPresent = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.core.event.EventBus.class).getIfAvailable();
        String source = store == null ? "无"
                : store instanceof YmlOutboundWhitelistStore ? "yml rules"
                : store.getClass().getSimpleName();
        log.info("[scorpio] outbound 已装配（profile: {} | 策略源: {} | 熔断: {} | "
                        + "签名场景: {} 个 | 审计: {}（自报注册 {} 条） | bulkhead: {} | 超时: {}/{}/{}/{}）",
                profile,
                source,
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(CircuitBreakerManager.class)
                        .getIfAvailable()) ? "protection" : "缺席（放行）",
                properties.getSignedScenes().size(),
                ObjectUtil.isNotNull(mqPresent) ? "mq 事件+日志双轨" : "纯日志降级",
                registered,
                properties.getBulkhead().getMaxConcurrent(),
                properties.getConnectTimeout(), properties.getReadTimeout(),
                properties.getWriteTimeout(), properties.getCallTimeout());
    }

    private int registerAuditEvent() {
        if (!org.springframework.util.ClassUtils.isPresent(
                "com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry",
                getClass().getClassLoader())) {
            return 0;
        }
        try {
            Class<?> registryType = Class.forName("com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry");
            Object registry = applicationContext.getBeanProvider(registryType).getIfAvailable();
            if (registry == null) {
                return 0;
            }
            java.lang.reflect.Method register = registryType.getMethod("register", String.class, Class.class);
            return (int) register.invoke(registry,
                    DomainEventRegistry.resolveEventType(OutboundAuditEvent.class),
                    OutboundAuditEvent.class);
        } catch (ReflectiveOperationException ex) {
            return 0;
        }
    }

    /**
     * yml {@code scorpio.outbound.rules} 非空。
     */
    public static class OutboundRulesPresentCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            List<ScorpioOutboundProperties.RuleSpec> rules = Binder.get(context.getEnvironment())
                    .bind(OutboundConstants.CONFIG_PREFIX + ".rules",
                            Bindable.listOf(ScorpioOutboundProperties.RuleSpec.class))
                    .orElse(List.of());
            return !rules.isEmpty();
        }
    }
}
