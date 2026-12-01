package com.lvpb.scorpio.framework.open.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * open 模块配置面（28 号规格——全键有消费点纪律）
 *
 * <p><b>enabled 缺省 false</b>（06 号"默认关闭"——开放接入显式 opt-in；true 时
 * 启动防线查 Redis 底座在场，28 号 Q8）。防线的窗口/退避参数不复读 protection
 * 签名域（scorpio.protection.sign.* 既有面），open 只持幂等/策略自身参数。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.open")
public class ScorpioOpenProperties {

    /**
     * 模块总开关（缺省 false——开启即全防线 fail-closed）
     */
    private boolean enabled = false;

    /**
     * 配置路径列表（28 号 Q3 声明辅通道——存量接口零侵入批量开放，全局默认行为）
     */
    private List<String> paths = new ArrayList<>();

    /**
     * 幂等参数（Q4）
     */
    private Idempotency idempotency = new Idempotency();

    /**
     * 动态策略参数（Q3——快照校准兜底间隔）
     */
    private Policy policy = new Policy();

    /**
     * 幂等段。
     */
    @Data
    public static class Idempotency {

        /**
         * 快照 TTL（重试回放窗口——缺省 24h）
         */
        private Duration snapshotTtl = Duration.ofHours(24);

        /**
         * 锁等待（同键并发第二请求的等待窗——超时 409 冲突）
         */
        private Duration lockWait = Duration.ofSeconds(3);
    }

    /**
     * 动态策略段。
     */
    @Data
    public static class Policy {

        /**
         * 快照定时校准间隔（policy 三通道同款兜底——非正数关闭校准）
         */
        private Duration refreshInterval = Duration.ofSeconds(30);
    }
}
