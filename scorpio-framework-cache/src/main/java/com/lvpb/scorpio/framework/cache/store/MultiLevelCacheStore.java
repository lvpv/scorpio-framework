package com.lvpb.scorpio.framework.cache.store;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.cache.codec.TypedCacheCodec;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.message.CacheInvalidationMessage;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.StatusListener;

import java.util.UUID;

/**
 * 双级存储 MULTI（24 号 Q3——L1 Caffeine + L2 RMapCache + RTopic 失效广播三防线）
 *
 * <p><b>读写路径</b>：读 L1 命中直返（0 网络）→ L2 命中回填 L1 → 双 miss；
 * 写 L2 先行 → L1 → 发布失效（write-invalidate——他实例旧 L1 清除）。</p>
 *
 * <p><b>三防线</b>（缺一不可——forge 生产实证）：① sourceId 自过滤（自己的失效
 * 已本地处理）；② 重连清空 L1（RTopic 订阅期断线重连瞬间清本地——兜住断线窗口
 * 丢消息，StatusListener.onSubscribe）；③ localTtl≤redisTtl 上界（注册期校验
 * fail-fast——最坏陈旧窗口=localTtl）。</p>
 *
 * <p><b>底座缺席降级</b>：RedissonClient null → L2 no-op、无广播——退化为纯 L1
 * 形态（本地继续干活，fail-open 宪法）。</p>
 *
 * @author lvpb
 */
public class MultiLevelCacheStore implements CacheStore {

    private final LocalCacheStore l1;
    private final RedisCacheStore l2;
    private final @Nullable RTopic topic;
    private final @Nullable Integer messageListenerId;
    private final @Nullable Integer statusListenerId;
    private final String sourceId;

    /**
     * 构造注入（含订阅注册）。
     *
     * @param redisson   Redisson 客户端（可空——降级纯 L1）
     * @param channel    广播通道名（{物理前缀}:invalidations——per-cache 通道）
     * @param mapName    L2 结构名
     * @param codec      参数化信封 codec（L2 用）
     * @param definition 缓存定义
     */
    public MultiLevelCacheStore(@Nullable RedissonClient redisson, String channel,
                                 String mapName, TypedCacheCodec codec,
                                 tools.jackson.databind.ObjectMapper messageMapper,
                                 CacheDefinition definition) {
        this.l1 = new LocalCacheStore(definition);
        this.l2 = new RedisCacheStore(redisson, mapName, codec, definition);
        this.sourceId = UUID.randomUUID().toString();
        if (ObjectUtil.isNotNull(redisson)) {
            // 消息通道独立 codec：消息类型编译期固定，CacheMessageCodec 直按消息类型编解码
            //（批 7 集测实证：TypedCacheCodec 的参数化信封 schema 不适配消息形态——
            //  消息字段会被信封 schema 吞掉致广播失效；官方 Jackson3Codec implements
            //  JsonCodec 非 Codec 接口不能进 getTopic）
            RTopic createdTopic = null;
            Integer messageListener = null;
            Integer statusListener = null;
            try {
                createdTopic = redisson.getTopic(channel,
                        new com.lvpb.scorpio.framework.cache.codec.CacheMessageCodec(messageMapper));
                // 防线①：sourceId 自过滤——自己的失效已本地处理
                messageListener = createdTopic.addListener(CacheInvalidationMessage.class,
                        (channelName, message) -> {
                            if (!sourceId.equals(message.sourceId())) {
                                if (ObjectUtil.isNull(message.key())) {
                                    l1.clear();
                                } else {
                                    l1.evict(message.key());
                                }
                            }
                        });
                // 防线②：订阅期重连清空 L1（断线窗口丢消息的兜底）
                statusListener = createdTopic.addListener(new StatusListener() {
                    @Override
                    public void onSubscribe(String subscribedChannel) {
                        l1.clear();
                    }

                    @Override
                    public void onUnsubscribe(String unsubscribedChannel) {
                        // 生命周期末态无需处理
                    }
                });
            } catch (Exception e) {
                // 订阅失败降级（批 8 评审 fail-open）：无广播仍可 L1/L2 工作——
                // 最坏他实例陈旧至 localTtl（TTL 上界防线兜底），不炸定义注册/业务调用
                messageListener = null;
                statusListener = null;
            }
            this.topic = createdTopic;
            this.messageListenerId = messageListener;
            this.statusListenerId = statusListener;
        } else {
            this.topic = null;
            this.messageListenerId = null;
            this.statusListenerId = null;
        }
    }

    /**
     * 双级读：L1 → L2（命中回填 L1）→ 双 miss。
     *
     * @param key 逻辑 key
     * @return 查找结果
     */
    @Override
    public CacheLookup get(String key) {
        CacheLookup local = l1.get(key);
        if (local.hit()) {
            return local;
        }
        CacheLookup remote = l2.get(key);
        if (remote.hit()) {
            // 回填 L1（信封 TTL 按定义——null 值用 nullTtl 占位）。
            // P1-22 修复：putIfAbsent 条件回填——此前无条件 put 会用 L2 读到的
            // 旧值覆盖并发 put 刚写入 L1 的新值（publish 自过滤不失效本实例），
            // 本实例此后持续读旧值直至 localTtl 过期
            l1.putIfAbsent(key, remote.value(), ObjectUtil.isNull(remote.value()));
        }
        return remote;
    }

    /**
     * 双级写 + 广播：L2 → L1 → 发布失效（他实例 L1 清除）。
     *
     * @param key       逻辑 key
     * @param value     值
     * @param nullValue 空值标记
     */
    @Override
    public void put(String key, @Nullable Object value, boolean nullValue) {
        l2.put(key, value, nullValue);
        l1.put(key, value, nullValue);
        publish(new CacheInvalidationMessage(sourceId, key));
    }

    /**
     * 双级失效 + 广播。
     *
     * @param key 逻辑 key
     */
    @Override
    public void evict(String key) {
        l2.evict(key);
        l1.evict(key);
        publish(new CacheInvalidationMessage(sourceId, key));
    }

    /**
     * 双级清空 + 整库广播（key=null 消息形态）。
     */
    @Override
    public void clear() {
        l2.clear();
        l1.clear();
        publish(new CacheInvalidationMessage(sourceId, null));
    }

    /**
     * 释放（广播失败不阻塞——finally 兜底；订阅随 topic 生命周期）。
     */
    @Override
    public void close() {
        // 退订（批 8 评审——forge 坑 15"监听器不反注册"免疫：先移除监听再释放）
        if (ObjectUtil.isNotNull(topic)) {
            try {
                if (ObjectUtil.isNotNull(messageListenerId)) {
                    topic.removeListener(messageListenerId);
                }
                if (ObjectUtil.isNotNull(statusListenerId)) {
                    topic.removeListener(statusListenerId);
                }
            } catch (Exception e) {
                // 退订失败不阻塞（连接已断场景由 Redisson 自动清理）
            }
        }
        l1.close();
        l2.close();
    }

    private void publish(CacheInvalidationMessage message) {
        if (ObjectUtil.isNull(topic)) {
            return;
        }
        try {
            topic.publish(message);
        } catch (Exception e) {
            // 广播失败不阻塞业务（fail-open——最坏他实例陈旧至 localTtl）
        }
    }
}
