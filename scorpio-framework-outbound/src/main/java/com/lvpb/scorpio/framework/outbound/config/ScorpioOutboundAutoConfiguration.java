package com.lvpb.scorpio.framework.outbound.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.event.DomainEventRegistry;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditEvent;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditPublisher;
import com.lvpb.scorpio.framework.outbound.client.OkHttpSecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.outbound.policy.OutboundPolicyResolver;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistSnapshot;
import com.lvpb.scorpio.framework.outbound.policy.OutboundWhitelistStore;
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
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.HashSet;
import java.util.List;

/**
 * outbound 模块自动装配（29 号规格——批 6 装配收口）。
 *
 * <p><b>对外 SPI 清单</b>（§5.2 归属声明）：OutboundWhitelistStore（S-Degrade——
 * 必需性跟场景启用走[Q1]）/ OutboundSceneDefinition（S-Default 注册表——业务
 * Bean 即注册）/ OutboundRequestSigner（S-Default HMAC 镜像）/ OutboundSecretProvider
 * （S-Default 配置面 FPC1 fail-open）。</p>
 *
 * <p><b>启动防线</b>（Q1）：启用白名单控制的场景存在且 Store 缺席 → 启动失败；
 * 策略快照严格加载（数据侧红线 fail-fast）→ 场准校准启动。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = OutboundConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioOutboundProperties.class)
public class ScorpioOutboundAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioOutboundProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioOutboundAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                             @NonNull ScorpioOutboundProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 场景注册表（枚举+SPI Bean 装配期合并）。
     *
     * @param businessDefinitions 业务场景定义 Bean 集
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundSceneRegistry outboundSceneRegistry(
            ObjectProvider<OutboundSceneDefinition> businessDefinitions) {
        return new OutboundSceneRegistry(businessDefinitions.orderedStream().toList());
    }

    /**
     * 白名单快照（三通道——Store 可空全免管形态）。
     *
     * @param storeProvider    Store Provider
     * @param redissonProvider Redisson Provider（广播）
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
     * 白名单裁决器（快照只读消费）。
     *
     * @param snapshot      快照
     * @param sceneRegistry 场景注册表
     * @return 裁决器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundPolicyResolver outboundPolicyResolver(
            OutboundWhitelistSnapshot snapshot, OutboundSceneRegistry sceneRegistry) {
        return new OutboundPolicyResolver(snapshot, properties, sceneRegistry);
    }

    /**
     * 韧性护栏（bulkhead+熔断——protection 复用）。
     *
     * @param redissonProvider Redisson Provider
     * @param circuitBreakerManager 熔断管理器
     * @return 护栏
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundResilienceGuard outboundResilienceGuard(
            ObjectProvider<RedissonClient> redissonProvider,
            CircuitBreakerManager circuitBreakerManager) {
        return new OutboundResilienceGuard(redissonProvider.getIfAvailable(),
                circuitBreakerManager, properties.getBulkhead().getMaxConcurrent());
    }

    /**
     * 配置面密钥实现（FPC1 fail-open——crypto 解密服务 ObjectProvider 反射接）。
     *
     * @param fpc1DecryptorProvider VersionedPersistentCryptoService Provider（可空）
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
     * HMAC 镜像签名器（Q7——supports 由签名场景集配置驱动）。
     *
     * @param secretProvider 密钥面
     * @return 签名器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundRequestSigner hmacSha256OutboundSigner(OutboundSecretProvider secretProvider) {
        return new HmacSha256OutboundSigner(new HashSet<>(properties.getSignedScenes()));
    }

    /**
     * 审计发布器（mq 事件+slf4j 双轨 fail-open）。
     *
     * @param eventBusProvider EventBus Provider
     * @return 发布器
     */
    @Bean
    @ConditionalOnMissingBean
    public OutboundAuditPublisher outboundAuditPublisher(
            ObjectProvider<com.lvpb.scorpio.framework.core.event.EventBus> eventBusProvider) {
        return new OutboundAuditPublisher(eventBusProvider, properties);
    }

    /**
     * 受控出站客户端（唯一交通工具——业务 Bean 覆盖即换实现面）。
     *
     * @param sceneRegistry   场景注册表
     * @param policyResolver  白名单裁决器
     * @param resilienceGuard 韧性护栏
     * @param signersProvider 签名器集
     * @param secretProvider  密钥面
     * @param auditPublisher  审计发布器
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
     * 启动收口：Store 必需防线（Q1）→ 严格加载 → 校准启动 → 审计事件自报注册 → 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        OutboundWhitelistSnapshot snapshot = applicationContext.getBean(OutboundWhitelistSnapshot.class);
        // Q1 防线：启用白名单控制的场景存在且 Store 缺席 → 启动失败
        if (snapshot.anySceneControlEnabled(properties.getSceneDefaultPolicyMode())
                && ObjectUtil.isNull(applicationContext.getBeanProvider(
                        OutboundWhitelistStore.class).getIfAvailable())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_STORE_REQUIRED);
        }
        snapshot.reloadStrict();
        snapshot.startCalibration();
        // 审计事件自报注册（mq optional——按类名探测避免 CNFE）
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
                            DomainEventRegistry.resolveEventType(OutboundAuditEvent.class),
                            OutboundAuditEvent.class);
                }
            } catch (ReflectiveOperationException ignored) {
                // mq 缺席：审计降级纯日志
            }
        }
        Object mqPresent = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.core.event.EventBus.class).getIfAvailable();
        log.info("[scorpio] outbound {} 已装配（白名单控制缺省档: {} | Store: {} | 熔断: {} | "
                        + "签名场景: {} 个 | 审计: {}（自报注册 {} 条） | bulkhead: {} | 超时: {}/{}/{}/{}）",
                VersionUtils.resolveRevision(ScorpioOutboundAutoConfiguration.class),
                properties.getSceneDefaultPolicyMode(),
                ObjectUtil.isNull(applicationContext.getBeanProvider(
                        OutboundWhitelistStore.class).getIfAvailable())
                        ? "缺席（全免管——需启用时先实现 Store）"
                        : "在场",
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(
                        CircuitBreakerManager.class).getIfAvailable()) ? "protection 跨实例态" : "缺席",
                properties.getSignedScenes().size(),
                ObjectUtil.isNotNull(mqPresent) ? "mq 事件+日志双轨" : "纯日志降级",
                registered,
                properties.getBulkhead().getMaxConcurrent(),
                properties.getConnectTimeout(), properties.getReadTimeout(),
                properties.getWriteTimeout(), properties.getCallTimeout());
    }
}
