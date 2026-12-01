package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * mq 模块配置面（27 号 Q3/Q4/Q6 裁决——全键有消费点纪律）
 *
 * <p>outbox.enabled 缺省 <b>false</b>（06 号"LOCAL 默认可用"——可靠投递为显式
 * opt-in：声明 true 时装配期防线查 Store 在场，Q1 防线 1）；broadcast.enabled
 * 缺省 true（轻能力，Redis 缺席自动降级本地一发）。</p>
 *
 * <p>transport 二段式（追加裁决）：transport=local|redis|queue；queue.type=
 * rocketmq（缺省）——rabbitmq/kafka 经业务自定义 EventTransport Bean 扩展。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.mq")
public class ScorpioMqProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * 投递通道类别：local（缺省——本实例 Spring）| redis（Stream 消费组跨实例）| queue（专业中间件）
     */
    private TransportMode transport = TransportMode.LOCAL;

    /**
     * queue 类别下的具体中间件配置（transport=queue 时生效）
     */
    private Queue queue = new Queue();

    /**
     * 事件类型注册表扫描包（空=全 classpath 扫描——Q7 三态扫描）
     */
    private List<String> eventPackages = new ArrayList<>();

    /**
     * 可靠投递设施（Outbox）——缺省 false：LOCAL/BROADCAST 部署零负担；显式声明才启用
     */
    private Outbox outbox = new Outbox();

    /**
     * 广播（RTopic——Redis 缺席自动降级本地一发+WARN）
     */
    private Broadcast broadcast = new Broadcast();

    /**
     * 投递通道类别（27 号追加裁决——三段阶梯）。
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
         * Redis Stream 通道裁剪上限（41 号遗留⑥：原硬编码 10_000——Stream 通道
         * 长度上限，投递时 trimNonStrict 裁掉已消费旧消息防无界增长；按业务
         * 事件量与留存需要调整）
         */
        private int streamMaxLen = 10_000;
    }

    /**
     * Outbox 配置（Q4 默认参数全可配）。
     */
    @Data
    public static class Outbox {

        /**
         * 启用可靠投递（缺省 false——显式声明；true 时装配期防线查 Store）
         */
        private boolean enabled = false;
        /**
         * 调度间隔（Q4：5s 缺省）
         */
        private Duration dispatchInterval = Duration.ofSeconds(5);

        /**
         * 每次认领上限（Q4：100）
         */
        private int batchSize = 100;

        /**
         * 投递租约（Q4：30s——认领者崩溃后其他实例接管窗口）
         */
        private Duration leaseDuration = Duration.ofSeconds(30);

        /**
         * 死信线（Q4：8 次）
         */
        private int maxRetries = 8;

        /**
         * 退避表（Q4：8 档离散缺省——可配置覆盖）
         */
        private List<Duration> backoff = new ArrayList<>(List.of(MqConstants.DEFAULT_BACKOFF));

        /**
         * DELIVERED 保留期（Q4：7d）
         */
        private Duration retention = Duration.ofDays(7);

        /**
         * 清理每批上限（Q4：500——随调度自平衡）
         */
        private int cleanupBatch = 500;

        /**
         * payload 上限（Q8：256KB）
         */
        private int payloadMaxBytes = 262144;
    }

    /**
     * 广播配置。
     */
    @Data
    public static class Broadcast {

        /**
         * 广播开关（缺省 true——Redis 缺席自动降级本地一发，无需 opt-in）
         */
        private boolean enabled = true;
    }
}
