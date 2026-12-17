package com.lvpb.scorpio.framework.mq.constant;

import java.time.Duration;

/**
 * mq 模块常量（key 空间与默认参数的单一事实源）
 *
 * <p>广播通道、Outbox 表名、默认退避表——跨文件契约收敛本类（4.1 纪律）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class MqConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.mq";

    /**
     * 广播通道前缀（按事件类型分子通道——redis-cli 可按类型 MONITOR）
     */
    public static final String BROADCAST_CHANNEL_PREFIX = "scorpio:mq:broadcast:";

    /**
     * 广播模式订阅通配（RPatternTopic 一个订阅全覆盖所有子通道——新类型零注册）
     */
    public static final String BROADCAST_CHANNEL_PATTERN = BROADCAST_CHANNEL_PREFIX + "*";




    /**
     * 默认退避表（8 档离散，非纯指数：前密捕捉瞬时故障、后疏给慢恢复留窗口）
     */
    public static final Duration[] DEFAULT_BACKOFF = {
            Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(30),
            Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(5),
            Duration.ofMinutes(10), Duration.ofMinutes(30)
    };

    /**
     * Redis Stream Transport 通道名（跨实例消费组工作队列）
     */
    public static final String STREAM_CHANNEL = "scorpio:mq:stream:relay";

    /**
     * 毒消息死信流（原流键 + :dead）。写入后再确认原消息，避免 PEL 被未知类型堵住。
     */
    public static final String STREAM_DEAD_CHANNEL = STREAM_CHANNEL + ":dead";

    /**
     * Redis Stream 消费组名
     */
    public static final String STREAM_GROUP = "scorpio-mq-relay";

    private MqConstants() {
    }
}
