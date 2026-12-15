package com.lvpb.scorpio.framework.websocket.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import com.lvpb.scorpio.framework.websocket.router.ClusterRouterFactory;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.NettyRealtimeServer;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 装配契约：缺省不创建 Bean；没有认证器不监听；redis 档没有客户端则启动失败。
 */
class WebsocketAssemblyContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ScorpioWebsocketAutoConfiguration.class,
                    RedisRealtimeRouterConfiguration.class))
            .withPropertyValues("spring.main.banner-mode=off", "spring.jmx.enabled=false");

    @Test
    void enabledDefaultsToOffAndCreatesNoBeans() {
        ScorpioWebsocketProperties properties = new ScorpioWebsocketProperties();
        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getRouter()).isEqualTo("auto");
        assertThat(properties.getHost()).isEqualTo("0.0.0.0");
        assertThat(properties.getPort()).isEqualTo(18081);
        assertThat(properties.getPath()).isEqualTo("/ws");

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(RealtimePushService.class);
            assertThat(context).doesNotHaveBean(RealtimeRouter.class);
            assertThat(context).doesNotHaveBean(NettyRealtimeServer.class);
            assertThat(context).doesNotHaveBean(WebsocketMetrics.class);
            assertThat(context).doesNotHaveBean(ClusterRouterFactory.class);
        });
    }

    @Test
    void missingAuthenticatorDoesNotListenAndPushFails() {
        runner.withPropertyValues("scorpio.websocket.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(NettyRealtimeServer.class);
            assertThat(context.getBean(RealtimeRouter.class)).isInstanceOf(LocalRealtimeRouter.class);
            RealtimePushService push = context.getBean(RealtimePushService.class);
            assertThatThrownBy(() -> push.pushToUser(1L, 2L, "system.notice", Map.of("text", "hi")))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(WebsocketReason.WEBSOCKET_AUTHENTICATOR_REQUIRED);
            assertThatThrownBy(() -> push.kick(1L, 2L, "bye"))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(WebsocketReason.WEBSOCKET_AUTHENTICATOR_REQUIRED);
            assertThat(push.stats()).contains("accepted=0").contains("undelivered=0");
        });
    }

    @Test
    void routerRedisWithoutClientFailsStartup() {
        runner.withPropertyValues(
                "scorpio.websocket.enabled=true",
                "scorpio.websocket.router=redis").run(context -> {
            assertThat(context).hasFailed();
            assertReason(context.getStartupFailure(), WebsocketReason.WEBSOCKET_REDIS_CLIENT_REQUIRED);
        });
    }

    @Test
    void routerLocalStaysLocal() {
        runner.withPropertyValues(
                "scorpio.websocket.enabled=true",
                "scorpio.websocket.router=local").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(RealtimeRouter.class).mode()).isEqualTo("local");
            assertThat(context).doesNotHaveBean(NettyRealtimeServer.class);
        });
    }

    @Test
    void invalidRouterFailsStartup() {
        runner.withPropertyValues(
                "scorpio.websocket.enabled=true",
                "scorpio.websocket.router=banana").run(context -> {
            assertThat(context).hasFailed();
            assertReason(context.getStartupFailure(), WebsocketReason.WEBSOCKET_CONFIG_INVALID);
        });
    }

    @Test
    void autoWithoutRedissonClassUsesLocalRouter() {
        new ApplicationContextRunner()
                .withClassLoader(new FilteredClassLoader(RedissonClient.class))
                .withConfiguration(AutoConfigurations.of(
                        ScorpioWebsocketAutoConfiguration.class,
                        RedisRealtimeRouterConfiguration.class))
                .withPropertyValues(
                        "spring.main.banner-mode=off",
                        "scorpio.websocket.enabled=true",
                        "scorpio.websocket.router=auto")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(RealtimeRouter.class)).isInstanceOf(LocalRealtimeRouter.class);
                    assertThat(context).doesNotHaveBean(ClusterRouterFactory.class);
                    assertThat(context).doesNotHaveBean(NettyRealtimeServer.class);
                });
    }

    private static void assertReason(Throwable failure, WebsocketReason reason) {
        assertThat(chain(failure)).anySatisfy(item -> {
            assertThat(item).isInstanceOf(FrameworkException.class);
            assertThat(((FrameworkException) item).getReason()).isEqualTo(reason);
        });
    }

    private static List<Throwable> chain(Throwable failure) {
        List<Throwable> all = new ArrayList<>();
        Throwable current = failure;
        while (current != null && !all.contains(current)) {
            all.add(current);
            current = current.getCause();
        }
        return all;
    }
}
