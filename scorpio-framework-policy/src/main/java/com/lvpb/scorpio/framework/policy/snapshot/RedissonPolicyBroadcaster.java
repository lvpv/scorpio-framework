package com.lvpb.scorpio.framework.policy.snapshot;

import com.lvpb.scorpio.framework.policy.constant.PolicyConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.MessageListener;
import org.redisson.api.listener.StatusListener;
import org.redisson.client.codec.StringCodec;

import java.util.Objects;
import java.util.UUID;

/**
 * RTopic 策略刷新广播器（cache 三通道样板移植）
 *
 * <p><b>本类仅在 Redisson 在场时经条件装配加载</b>（policy 对 cache 为 optional
 * 依赖——本类任何 redisson 类型引用都不得外泄到无守卫的装配面）。</p>
 *
 * <p><b>三防线</b>（MultiLevelCacheStore 样板）：① sourceId 自过滤——本实例
 * refresh 已重载，收到自己的广播不再重载；② 订阅（含断线重连）触发重载——
 * 兜住断线窗口丢消息；③ 定时校准兜底（在 PolicySnapshot，不在本类）。</p>
 *
 * <p><b>消息协议</b>：纯 String {@code sourceId|description}（StringCodec——
 * 零自建 Codec，redis-cli MONITOR 可直读；description 仅观测用，含 {@code |}
 * 时首段为 sourceId 不受影响）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class RedissonPolicyBroadcaster implements PolicyRefreshBroadcaster {

    private final PolicySnapshot snapshot;
    private final String sourceId;
    private final @Nullable RTopic topic;
    private final @Nullable Integer messageListenerId;
    private final @Nullable Integer statusListenerId;

    /**
     * 构造注入（含订阅注册）。
     *
     * @param redisson Redisson 客户端（在场——守卫由装配面保证）
     * @param channel  广播通道名（{@link PolicyConstants#REFRESH_CHANNEL}）
     * @param snapshot 快照（收到广播时重载）
     */
    public RedissonPolicyBroadcaster(@NonNull RedissonClient redisson, @NonNull String channel,
                                     @NonNull PolicySnapshot snapshot) {
        this.snapshot = snapshot;
        this.sourceId = UUID.randomUUID().toString();
        RTopic createdTopic;
        Integer messageListener;
        Integer statusListener;
        try {
            createdTopic = redisson.getTopic(channel, StringCodec.INSTANCE);
            // 防线①：sourceId 自过滤
            messageListener = createdTopic.addListener(String.class,
                    (MessageListener<String>) (channelName, message) -> onMessage(message));
            // 防线②：订阅（含重连）即重载——断线窗口丢消息的兜底
            statusListener = createdTopic.addListener(new StatusListener() {
                /**
                 * 订阅或重连后重新加载快照，补上断线期间丢失的刷新。
                 *
                 * @param subscribedChannel 通道名
                 */
                @Override
                public void onSubscribe(String subscribedChannel) {
                    snapshot.reloadQuietly("广播订阅/重连");
                }

                /**
                 * 退订回调。不重新加载快照。
                 *
                 * @param unsubscribedChannel 通道名
                 */
                @Override
                public void onUnsubscribe(String unsubscribedChannel) {
                    // 生命周期末态无需处理
                }
            });
        } catch (Exception e) {
            // 订阅失败降级（fail-open）：无广播仍可本地刷新+校准，不炸装配
            log.error("[scorpio][policy] 刷新通道订阅失败（单实例降级——本实例刷新照常，跨实例靠定时校准兜底）: {}",
                    e.getMessage(), e);
            createdTopic = null;
            messageListener = null;
            statusListener = null;
        }
        this.topic = createdTopic;
        this.messageListenerId = messageListener;
        this.statusListenerId = statusListener;
    }

    /**
     * 广播刷新信号（fail-open——失败不阻塞本地刷新，他实例最坏延迟至校准）。
     *
     * @param description 变更描述（可空）
     */
    @Override
    public void broadcast(@Nullable String description) {
        RTopic current = topic;
        if (Objects.isNull(current)) {
            return;
        }
        try {
            current.publish(sourceId + "|" + (Objects.isNull(description) ? "" : description));
        } catch (Exception e) {
            log.warn("[scorpio][policy] 刷新广播失败（本实例已重载——他实例最坏延迟至定时校准）: {}", e.getMessage());
        }
    }

    /**
     * 生命周期收尾（装配 destroyMethod）。
     */
    public void close() {
        RTopic current = topic;
        if (Objects.isNull(current)) {
            return;
        }
        try {
            if (Objects.nonNull(messageListenerId)) {
                current.removeListener(messageListenerId);
            }
            if (Objects.nonNull(statusListenerId)) {
                current.removeListener(statusListenerId);
            }
        } catch (Exception e) {
            // 退订失败不阻塞（连接已断场景由 Redisson 自动清理）
        }
    }

    private void onMessage(String message) {
        int sep = message.indexOf('|');
        String sender = sep < 0 ? message : message.substring(0, sep);
        if (sourceId.equals(sender)) {
            return;
        }
        String reason = sep < 0 ? "" : message.substring(sep + 1);
        snapshot.reloadQuietly("广播: " + reason);
    }
}