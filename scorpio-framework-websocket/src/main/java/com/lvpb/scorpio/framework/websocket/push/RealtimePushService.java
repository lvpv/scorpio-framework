package com.lvpb.scorpio.framework.websocket.push;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.channel.ChannelKey;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;

import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 服务端推送入口。类型校验在调用线程同步失败。
 * 没有认证器时每次投递和踢线立即抛 {@link WebsocketReason#WEBSOCKET_AUTHENTICATOR_REQUIRED}，不计数为送达。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class RealtimePushService implements DisposableBean {

    private final RealtimeRouter router;
    private final RealtimeTypeRegistry types;
    private final WebsocketMetrics metrics;
    private final boolean authenticatorPresent;
    private final ExecutorService pushExecutor;

    /**
     * @param router                路由器
     * @param types                 类型表
     * @param metrics               指标
     * @param authenticatorPresent  容器里是否有认证器。没有时不创建执行器
     */
    public RealtimePushService(RealtimeRouter router, RealtimeTypeRegistry types,
                               WebsocketMetrics metrics, boolean authenticatorPresent) {
        this.router = router;
        this.types = types;
        this.metrics = metrics;
        this.authenticatorPresent = authenticatorPresent;
        this.pushExecutor = authenticatorPresent ? newExecutor(metrics) : null;
    }

    /**
     * 推送到用户的全部会话。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param type     已注册类型
     * @param payload  载荷。不要放 Token 或密码
     */
    public void pushToUser(Long tenantId, Long userId, String type, Object payload) {
        dispatch(type, () -> router.routeToSession(tenantId, userId, null,
                message(type, ChannelKey.user(tenantId, userId).raw(), payload)));
    }

    /**
     * 推送到房间。
     *
     * @param tenantId 租户
     * @param roomId   房间
     * @param type     已注册类型
     * @param payload  载荷
     */
    public void pushToRoom(Long tenantId, String roomId, String type, Object payload) {
        dispatch(type, () -> router.routeToChannel(ChannelKey.room(tenantId, roomId).raw(),
                message(type, ChannelKey.room(tenantId, roomId).raw(), payload)));
    }

    /**
     * 推送到租户频道。
     *
     * @param tenantId 租户
     * @param type     已注册类型
     * @param payload  载荷
     */
    public void pushToTenant(Long tenantId, String type, Object payload) {
        dispatch(type, () -> router.routeToChannel(ChannelKey.tenant(tenantId).raw(),
                message(type, ChannelKey.tenant(tenantId).raw(), payload)));
    }

    /**
     * 平台广播。订阅侧仍按权限过滤。
     *
     * @param type    已注册类型
     * @param payload 载荷
     */
    public void broadcastPlatform(String type, Object payload) {
        dispatch(type, () -> router.routeToChannel(ChannelKey.platform().raw(),
                message(type, ChannelKey.platform().raw(), payload)));
    }

    /**
     * 向该用户的连接发送 auth.kickout，再以 4408 关闭。Redis 档位同步到其他节点。
     * 在调用线程执行，不进入可丢弃的推送队列。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param reason   原因
     */
    public void kick(Long tenantId, Long userId, String reason) {
        requireAuthenticator();
        router.kick(tenantId, userId, reason);
    }

    /**
     * 追加业务类型。
     *
     * @param extra 类型
     */
    public void registerTypes(Collection<String> extra) {
        types.addAll(extra);
    }

    /**
     * 分项指标。不含「调用没抛异常」这种送达数。
     *
     * @return 指标文本
     */
    public String stats() {
        return metrics.format() + " router=" + router.mode();
    }

    /**
     * 停掉推送执行器。
     */
    public void shutdown() {
        if (Objects.isNull(pushExecutor)) {
            return;
        }
        pushExecutor.shutdown();
        try {
            if (!pushExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
                pushExecutor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            pushExecutor.shutdownNow();
        }
    }

    /**
     * destroy。
     */
    @Override
    public void destroy() {
        shutdown();
        router.shutdown();
    }

    private void dispatch(String type, Runnable action) {
        requireAuthenticator();
        types.requireRegistered(type);
        try {
            pushExecutor.execute(() -> {
                try {
                    action.run();
                } catch (RuntimeException ex) {
                    log.error("[scorpio][websocket] 推送路由失败", ex);
                }
            });
            metrics.accepted();
        } catch (RejectedExecutionException ex) {
            // 队列满时策略已经记了 dropped。
        }
    }

    private void requireAuthenticator() {
        if (!authenticatorPresent) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_AUTHENTICATOR_REQUIRED);
        }
    }

    private static RealtimeFrame message(String type, String channel, Object payload) {
        return RealtimeFrame.message(type, channel, newId(), payload);
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static ExecutorService newExecutor(WebsocketMetrics metrics) {
        return new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(1000),
                runnable -> {
                    Thread thread = new Thread(runnable, "scorpio-ws-push");
                    thread.setDaemon(true);
                    return thread;
                },
                (runnable, executor) -> {
                    metrics.dropped();
                    throw new RejectedExecutionException("scorpio websocket push queue is full");
                });
    }
}
