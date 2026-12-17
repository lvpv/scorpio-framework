package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * mq 模块配置面
 *
 * <p>profile 缺省 local；可靠档只认 {@code scorpio.mq.profile=reliable}。
 * broadcast.enabled 缺省 false。</p>
 *
 * <p>transport 二段式：transport=local|redis|queue；queue.type=
 * rocketmq（缺省）——rabbitmq/kafka 经业务自定义 EventTransport Bean 扩展。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.mq")
public class ScorpioMqProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * local：只做本进程 publish。reliable：落账并启动调度器。缺省 local。
     */
    private Profile profile = Profile.LOCAL;

    /**
     * 投递通道类别：local（缺省）| redis | queue
     */
    private TransportMode transport = TransportMode.LOCAL;

    /**
     * queue 类别下的具体中间件配置（transport=queue 时生效）
     */
    private Queue queue = new Queue();

    /**
     * 事件类型扫描包。空 = 不扫描。
     */
    private List<String> eventPackages = new ArrayList<>();

    /**
     * Outbox 调度参数（仅 profile=reliable 时生效）。
     */
    private Outbox outbox = new Outbox();

    /**
     * 广播。缺省关闭；关闭时调用 publishBroadcast 直接拒绝。
     */
    private Broadcast broadcast = new Broadcast();

    /**
     * 是否按可靠档运行。只认 {@link Profile#RELIABLE}。
     *
     * @return 可靠档返回 true
     */
    public boolean reliableEnabled() {
        return profile == Profile.RELIABLE;
    }

    /**
     * 投递档位。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public enum Profile {

        /**
         * 本进程事件。可靠三方法拒绝且不写账。
         */
        LOCAL,

        /**
         * 事务 Outbox。必须有 Store 和调度器。
         */
        RELIABLE
    }

    /**
     * 投递通道类别（三段阶梯）。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public enum TransportMode {

        /**
         * 本实例 Spring 事件（谁认领谁消费——全实例同构集群的缺省形态）
         */
        LOCAL,

        /**
         * Redis Stream 消费组（任意实例消费者拉取——消费者与认领者分离场景）
         */
        REDIS,

        /**
         * 专业消息中间件（跨实例跨应用——rocketmq 默认，可扩展）
         */
        QUEUE
    }

    /**
     * queue 类别配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Queue {

        /**
         * 中间件类型（缺省 rocketmq——rabbitmq/kafka 经自定义 EventTransport Bean 扩展）
         */
        private String type = "rocketmq";

        /**
         * RocketMQ nameServer 地址
         */
        private String nameServer = "127.0.0.1:9876";

        /**
         * RocketMQ topic（统一 topic——tag 承载 eventType）
         */
        private String topic = "scorpio-event";

        /**
         * 生产者组
         */
        private String producerGroup = "scorpio-mq-producer";

        /**
         * 消费者组
         */
        private String consumerGroup = "scorpio-mq-consumer";

        /**
         * Redis Stream 通道裁剪上限（原硬编码 10_000——Stream 通道
         * 长度上限，投递时 trimNonStrict 裁掉已消费旧消息防无界增长；按业务
         * 事件量与留存需要调整）
         */
        private int streamMaxLen = 10_000;
    }

    /**
     * Outbox 配置（默认参数全可配）。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Outbox {

        /**
         * 调度间隔（5s 缺省）
         */
        private Duration dispatchInterval = Duration.ofSeconds(5);

        /**
         * 每次认领上限（100）
         */
        private int batchSize = 100;

        /**
         * 投递租约（30s——认领者崩溃后其他实例接管窗口）
         */
        private Duration leaseDuration = Duration.ofSeconds(30);

        /**
         * 死信线（8 次）
         */
        private int maxRetries = 8;

        /**
         * 退避表（8 档离散缺省——可配置覆盖）
         */
        private List<Duration> backoff = new ArrayList<>(List.of(MqConstants.DEFAULT_BACKOFF));

        /**
         * DELIVERED 保留期（7d）
         */
        private Duration retention = Duration.ofDays(7);

        /**
         * 清理每批上限（500——随调度自平衡）
         */
        private int cleanupBatch = 500;

        /**
         * payload 上限（256KB）
         */
        private int payloadMaxBytes = 262144;
    }

    /**
     * 广播配置。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class Broadcast {

        /**
         * 广播开关。缺省 false。
         */
        private boolean enabled = false;
    }
}
