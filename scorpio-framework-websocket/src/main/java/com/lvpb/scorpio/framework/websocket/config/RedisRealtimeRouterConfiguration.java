package com.lvpb.scorpio.framework.websocket.config;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.router.ClusterRouterFactory;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.router.RedisRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import com.lvpb.scorpio.framework.websocket.session.RedisRealtimeSessionIndex;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import java.time.Duration;
import java.util.Objects;

/**
 * Redisson 在类路径上时提供 Redis 路由工厂。类不存在时本配置不会被加载。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@AutoConfiguration
@ConditionalOnClass(name = "org.redisson.api.RedissonClient")
@ConditionalOnProperty(prefix = WebsocketConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
public class RedisRealtimeRouterConfiguration {

    /**
     * @param redisson Redisson 客户端，可以没有 Bean
     * @return 工厂
     */
    @Bean
    @ConditionalOnMissingBean(ClusterRouterFactory.class)
    public ClusterRouterFactory clusterRouterFactory(ObjectProvider<RedissonClient> redisson) {
        return new ClusterRouterFactory() {
            @Override
            public boolean clientAvailable() {
                return Objects.nonNull(redisson.getIfAvailable());
            }

            @Override
            public RealtimeSessionIndex createIndex(String nodeId, Duration ttl) {
                return new RedisRealtimeSessionIndex(redisson.getObject(), nodeId, ttl);
            }

            @Override
            public RealtimeRouter createRouter(RealtimeSessionRegistry registry, WebsocketMetrics metrics,
                                               String nodeId, RealtimeSessionIndex index) {
                return new RedisRealtimeRouter(registry, redisson.getObject(), nodeId, metrics, index);
            }
        };
    }
}
