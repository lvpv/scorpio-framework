package com.lvpb.scorpio.framework.policy.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * policy 模块配置面（全键有消费点纪律）
 *
 * <p>五维度默认值可配优于硬编码——多形态项目默认策略不同（开放平台默认
 * AUTH=DISABLE 但内部管理默认 ENABLE）。默认值用布尔（默认层无 INHERIT
 * 语义——INHERIT 的回落目标即此值）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties(prefix = "scorpio.policy")
public class ScorpioPolicyProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * 快照定时校准间隔（默认 30s——cache 三通道样板兜底；非正数=关闭定时校准）
     */
    private Duration refreshInterval = Duration.ofSeconds(30);

    /**
     * 五维度默认策略（INHERIT 的回落目标——DB 零行时全接口生效此值）。
     */
    private Defaults defaults = new Defaults();

    /**
     * 默认策略段。
     */
    @Data
    public static class Defaults {

        /**
         * 默认鉴权开关（auth 消费）
         */
        private boolean auth = true;

        /**
         * 默认租户隔离开关（tenant 消费）
         */
        private boolean tenant = true;

        /**
         * 默认接口级限流开关（protection 消费——表覆盖行优先）
         */
        private boolean rateLimit = false;

        /**
         * 默认加密开关（建位不接线——归 crypto 将来消费）
         */
        private boolean encrypt = false;

        /**
         * 默认日志开关（建位不接线——归 log 将来消费）
         */
        private boolean log = false;
    }
}