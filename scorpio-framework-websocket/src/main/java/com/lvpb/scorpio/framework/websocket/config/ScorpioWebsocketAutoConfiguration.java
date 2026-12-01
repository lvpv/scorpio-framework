package com.lvpb.scorpio.framework.websocket.config;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.IdUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.router.RedisRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.NettyRealtimeServer;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import com.lvpb.scorpio.framework.websocket.spi.RealtimeMessageType;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * websocket 模块自动装配（36 号 Q10 装配收口）。
 *
 * <p><b>装配链</b>：{@code scorpio.websocket.enabled=true} 才装配 → 会话注册表 → 认证器（<b>缺席
 * 启动失败</b>——WEBSOCKET_AUTHENTICATOR_REQUIRED，连接无认证不可降级
 * fail-closed）→ 频道授权器（缺席 DENY_ALL 保守缺省——ROOM/DEVICE 拒绝）→
 * 路由器分级（RedissonClient 在场 → Redis 路由；缺席 → 本地路由+WARN
 * [S-Degrade]）→ 推送服务（类型注册制：内置三+SPI 收集）→ Netty 服务器
 * （SmartLifecycle）→ 自知日志。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = WebsocketConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioWebsocketProperties.class)
public class ScorpioWebsocketAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioWebsocketProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面
     */
    public ScorpioWebsocketAutoConfiguration(ApplicationContext applicationContext,
                                             ScorpioWebsocketProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 会话注册表。
     *
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimeSessionRegistry realtimeSessionRegistry() {
        return new RealtimeSessionRegistry();
    }

    /**
     * 路由器（分级装配——RedissonClient 在场 Redis/缺席本地）。
     *
     * @param registry        会话注册表
     * @param redissonProvider Redisson Provider（可空——cache 缺席形态）
     * @return 路由器
     */
    @Bean
    @ConditionalOnMissingBean(RealtimeRouter.class)
    public RealtimeRouter realtimeRouter(RealtimeSessionRegistry registry,
                                         ObjectProvider<RedissonClient> redissonProvider) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(redisson)) {
            return new RedisRealtimeRouter(registry, redisson, nodeId());
        }
        log.warn("[scorpio][websocket] cache/Redisson 缺席——本地路由单实例形态（S-Degrade：跨实例推送不可达其他节点）");
        return new LocalRealtimeRouter(registry);
    }

    /**
     * 推送服务（类型注册制：内置三 + SPI 收集）。
     *
     * @param router    路由器
     * @param typeSpi   消息类型 SPI 集
     * @return 推送服务
     */
    @Bean
    @ConditionalOnMissingBean
    public RealtimePushService realtimePushService(RealtimeRouter router,
                                                   List<RealtimeMessageType> typeSpi) {
        Set<String> types = Stream.concat(
                Stream.of(WebsocketConstants.TYPE_AUTH_KICKOUT,
                        WebsocketConstants.TYPE_SYSTEM_NOTICE,
                        WebsocketConstants.TYPE_TASK_PROGRESS),
                typeSpi.stream().flatMap(spi -> spi.types().stream()))
                .collect(Collectors.toSet());
        return new RealtimePushService(router, types);
    }

    /**
     * Netty 服务器域（P1-5 评审重构——原认证器缺席返回 new Object() 占位：
     * 返回类型 Object 丢失探测语义[业务无法 @ConditionalOnBean(NettyRealtimeServer)]
     * +噪音 Bean+@ConditionalOnMissingBean 失效。重构为<b>嵌套条件装配</b>：
     * 认证器在场才装配真服务器——缺席即无此 Bean[探测语义自然恢复，与
     * trans G4 桥 ExcelBridgeConfiguration 同款形态——F14 评审 P1-4 同型]。
     * S-Degrade 语义保留：缺席不炸上下文[传递依赖零打扰]，WARN 自知+推送
     * 调用时报错）。
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(RealtimeAuthenticator.class)
    static class ServerConfiguration {

        /**
         * Netty 服务器（SmartLifecycle 启停托管）。
         *
         * @param authenticator      认证器（嵌套条件保证在位）
         * @param authorizerProvider 授权器 Provider（缺席 DENY_ALL）
         * @param registry           会话注册表
         * @param wsProperties       配置面（外部实例字段经参数注入——static 嵌套类）
         * @return 服务器
         */
        @Bean
        @ConditionalOnMissingBean
        public NettyRealtimeServer nettyRealtimeServer(RealtimeAuthenticator authenticator,
                                                       ObjectProvider<ChannelAuthorizer> authorizerProvider,
                                                       RealtimeSessionRegistry registry,
                                                       ScorpioWebsocketProperties wsProperties) {
            ChannelAuthorizer authorizer = authorizerProvider.getIfAvailable();
            if (ObjectUtil.isNull(authorizer)) {
                authorizer = ChannelAuthorizer.DENY_ALL;
            }
            return new NettyRealtimeServer(wsProperties, authenticator, authorizer, registry);
        }
    }

    /**
     * 启动收口：自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        logSelfAwareness();
    }

    /**
     * 节点标识（Redis 路由的回环丢弃锚——实例级随机）。
     */
    private String nodeId() {
        return IdUtil.fastSimpleUUID();
    }

    /**
     * 自知（启动日志——端口/路由形态/认证器/四限数值/类型数；认证器缺席
     * 时自知"服务器未启动"形态[WARN 在装配期已发，此处 INFO 补齐形态]）。
     */
    private void logSelfAwareness() {
        RealtimeRouter router = applicationContext.getBean(RealtimeRouter.class);
        RealtimePushService push = applicationContext.getBean(RealtimePushService.class);
        RealtimeAuthenticator authenticator = applicationContext.getBeanProvider(
                RealtimeAuthenticator.class).getIfAvailable();
        List<RealtimeMessageType> typeSpi = applicationContext.getBeanProvider(
                RealtimeMessageType.class).orderedStream().toList();
        if (ObjectUtil.isNull(authenticator)) {
            log.warn("[scorpio] websocket {} 已装配但服务器未启动（RealtimeAuthenticator 缺席——请引入"
                            + " scorpio-framework-auth 或自行注册认证器 Bean | 路由: {} | 消息类型: 内置3+SPI {}）",
                    VersionUtils.resolveRevision(ScorpioWebsocketAutoConfiguration.class),
                    "redis".equals(router.mode()) ? "Redis 跨实例" : "本地单实例",
                    typeSpi.stream().mapToInt(t -> t.types().size()).sum());
            return;
        }
        log.info("[scorpio] websocket {} 已装配（端口: {} 路径: {} | 路由: {} | 认证器: {} | "
                        + "四限: 心跳{} 空闲{} 用户连接{} 帧{}KB 速率{}条/s 水位{}/{} | "
                        + "消息类型: 内置3+SPI {} | {}）",
                VersionUtils.resolveRevision(ScorpioWebsocketAutoConfiguration.class),
                properties.getPort(), properties.getPath(),
                "redis".equals(router.mode()) ? "Redis 跨实例" : "本地单实例（S-Degrade）",
                authenticator.getClass().getSimpleName(),
                properties.getHeartbeatInterval(), properties.getIdleTimeout(),
                properties.getMaxConnectionsPerUser(), properties.getMaxFrameSize() / 1024,
                properties.getRateLimit().getMessagesPerSecond(),
                properties.getHighWaterMark(), properties.getLowWaterMark(),
                typeSpi.stream().mapToInt(t -> t.types().size()).sum(),
                push.stats());
    }
}
