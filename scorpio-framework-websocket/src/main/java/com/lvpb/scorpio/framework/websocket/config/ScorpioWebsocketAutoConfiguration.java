package com.lvpb.scorpio.framework.websocket.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.LocalRealtimePresence;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import com.lvpb.scorpio.framework.websocket.push.RealtimeTypeRegistry;
import com.lvpb.scorpio.framework.websocket.router.ClusterRouterFactory;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.NettyRealtimeServer;
import com.lvpb.scorpio.framework.websocket.session.NoOpRealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import com.lvpb.scorpio.framework.websocket.spi.RealtimeMessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * WebSocket 实时通道自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration(afterName = {
        "com.lvpb.scorpio.framework.auth.config.ScorpioAuthAutoConfiguration"
})
@ConditionalOnProperty(prefix = WebsocketConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioWebsocketProperties.class)
public class ScorpioWebsocketAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioWebsocketProperties properties;
    private final String nodeId = UUID.randomUUID().toString().replace("-", "");

    /**
     * @param applicationContext 应用上下文
     * @param properties         配置
     */
    public ScorpioWebsocketAutoConfiguration(ApplicationContext applicationContext,
                                             ScorpioWebsocketProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 进程内分项指标。
     *
     * @return 指标
     */
    @Bean
    @ConditionalOnMissingBean
    public WebsocketMetrics websocketMetrics() {
        return new WebsocketMetrics();
    }

    /**
     * 会话注册表。挤占锁在注册表的用户键上。
     *
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimeSessionRegistry realtimeSessionRegistry() {
        return new RealtimeSessionRegistry();
    }

    /**
     * 跨节点会话索引。本地档为空实现；Redis 档挂 Redis 集合。
     *
     * @param cluster Redis 工厂
     * @return 索引
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimeSessionIndex realtimeSessionIndex(ObjectProvider<ClusterRouterFactory> cluster) {
        if (!useRedis(cluster.getIfAvailable())) {
            return new NoOpRealtimeSessionIndex();
        }
        Duration ttl = properties.getIdleTimeout().multipliedBy(3);
        return cluster.getObject().createIndex(nodeId, ttl);
    }

    /**
     * 在线快照：本节点计数 + 可选索引 online 判定。
     *
     * @param registry 会话表
     * @param index    索引
     * @return 在线查询
     */
    @Bean
    @ConditionalOnMissingBean
    public LocalRealtimePresence localRealtimePresence(RealtimeSessionRegistry registry,
                                                       RealtimeSessionIndex index) {
        return new LocalRealtimePresence(registry, index);
    }

    /**
     * 内置三类型加上业务 SPI。
     *
     * @param typeSpi 业务类型
     * @return 类型表
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimeTypeRegistry realtimeTypeRegistry(ObjectProvider<RealtimeMessageType> typeSpi) {
        List<String> names = new ArrayList<>();
        names.add(WebsocketConstants.TYPE_AUTH_KICKOUT);
        names.add(WebsocketConstants.TYPE_SYSTEM_NOTICE);
        names.add(WebsocketConstants.TYPE_TASK_PROGRESS);
        typeSpi.orderedStream().flatMap(spi -> spi.types().stream()).forEach(names::add);
        return new RealtimeTypeRegistry(names);
    }

    /**
     * 按 router 档位选择本地或 Redis。redis 档没有客户端时启动失败。
     *
     * @param registry 会话注册表
     * @param metrics  指标
     * @param index    会话索引
     * @param cluster  Redis 工厂
     * @return 路由器
     */
    @Bean
    @ConditionalOnMissingBean(RealtimeRouter.class)
    public RealtimeRouter realtimeRouter(RealtimeSessionRegistry registry,
                                         WebsocketMetrics metrics,
                                         RealtimeSessionIndex index,
                                         ObjectProvider<ClusterRouterFactory> cluster) {
        ClusterRouterFactory factory = cluster.getIfAvailable();
        if (!useRedis(factory)) {
            if (properties.routerMode() == WebsocketRouterMode.AUTO) {
                log.warn("[scorpio][websocket] router=auto 且 RedissonClient 缺席，使用本地路由");
            } else if (Objects.nonNull(factory) && factory.clientAvailable()) {
                log.info("[scorpio][websocket] router=local，不使用已存在的 RedissonClient");
            }
            return new LocalRealtimeRouter(registry, metrics);
        }
        log.info("[scorpio][websocket] router={} ，使用 Redis 路由+会话索引 node={}",
                properties.routerMode().name().toLowerCase(), nodeId);
        return factory.createRouter(registry, metrics, nodeId, index);
    }

    /**
     * 推送服务。没有认证器时仍注册，但每次调用立即失败。
     *
     * @param router         路由器
     * @param types          类型表
     * @param metrics        指标
     * @param authenticators 认证器
     * @return 推送服务
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimePushService realtimePushService(RealtimeRouter router,
                                                   RealtimeTypeRegistry types,
                                                   WebsocketMetrics metrics,
                                                   ObjectProvider<RealtimeAuthenticator> authenticators) {
        return new RealtimePushService(router, types, metrics, Objects.nonNull(authenticators.getIfAvailable()));
    }

    /**
     * 全部单例就绪后执行启动检查。
     */
    @Override
    public void afterSingletonsInstantiated() {
        RealtimeRouter router = applicationContext.getBean(RealtimeRouter.class);
        RealtimePushService push = applicationContext.getBean(RealtimePushService.class);
        RealtimeAuthenticator authenticator = applicationContext
                .getBeanProvider(RealtimeAuthenticator.class).getIfAvailable();
        if (Objects.isNull(authenticator)) {
            log.warn("[scorpio][websocket] 已装配但未监听端口：没有 RealtimeAuthenticator，推送调用将失败 | 路由 {} | {}",
                    router.mode(), push.stats());
            return;
        }
        log.info("[scorpio][websocket] 已监听 {}:{}{} | 路由 {} | 节点 {} | {}",
                properties.getHost(), properties.getPort(), properties.getPath(),
                router.mode(), nodeId, push.stats());
    }

    private boolean useRedis(ClusterRouterFactory factory) {
        WebsocketRouterMode mode = properties.routerMode();
        boolean client = Objects.nonNull(factory) && factory.clientAvailable();
        if (mode == WebsocketRouterMode.REDIS && !client) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_REDIS_CLIENT_REQUIRED,
                    "scorpio.websocket.router=redis 但没有可用的 RedissonClient");
        }
        return mode != WebsocketRouterMode.LOCAL && client;
    }

    /**
     * 有认证器才监听端口。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(RealtimeAuthenticator.class)
    static class ServerConfiguration {

        /**
         * Netty 服务器。
         *
         * @param authenticator 认证器
         * @param authorizers   授权器
         * @param registry      会话注册表
         * @param router        路由器
         * @param types         类型表
         * @param metrics       指标
         * @param sessionIndex  会话索引
         * @param wsProperties  配置
         * @return 服务器
         */
        @Bean
        @ConditionalOnMissingBean
        public NettyRealtimeServer nettyRealtimeServer(RealtimeAuthenticator authenticator,
                                                       ObjectProvider<ChannelAuthorizer> authorizers,
                                                       RealtimeSessionRegistry registry,
                                                       RealtimeRouter router,
                                                       RealtimeTypeRegistry types,
                                                       WebsocketMetrics metrics,
                                                       RealtimeSessionIndex sessionIndex,
                                                       ScorpioWebsocketProperties wsProperties) {
            ChannelAuthorizer authorizer = authorizers.getIfAvailable();
            if (Objects.isNull(authorizer)) {
                authorizer = ChannelAuthorizer.DENY_ALL;
            }
            return new NettyRealtimeServer(wsProperties, authenticator, authorizer,
                    registry, router, types, metrics, sessionIndex);
        }
    }
}
