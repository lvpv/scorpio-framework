package com.lvpb.scorpio.framework.trans.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * trans 配置。缺省零配置即可翻译。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.trans")
public class ScorpioTransProperties {

    /**
     * 模块总开关（缺省 true）
     */
    private boolean enabled = true;

    /**
     * 缓存 TTL（受管通道与进程内 Map 共用，缺省 5 分钟）
     */
    private Duration cacheTtl = Duration.ofMinutes(5);

    /**
     * 未知值策略（模块级，无字段级覆盖；缺省 KEEP_VALUE）
     */
    private UnknownValuePolicy unknownValuePolicy = UnknownValuePolicy.KEEP_VALUE;

    /**
     * PLACEHOLDER 文案（缺省「未知」）
     */
    private String placeholderText = "未知";

    /**
     * Provider 异常是否抛出。缺省 false：warn 后本批走未知值策略。
     */
    private boolean strictProviderErrors = false;

    /**
     * 批查分片上限（缺省 1000）
     */
    private int maxBatchSize = 1000;

    /**
     * 嵌套深度上限。顶层 depth=0，depth 大于该值时停止该分支，同层其余字段仍翻。
     * 缺省 3，即顶层再加 3 层。
     */
    private int maxDepth = 3;

    /**
     * 为 true 时，当前线程没有租户则不查 Provider、不读写缓存，字段按未知值策略。
     * 缺省 false：无租户走 GLOBAL 段，不得写成租户 1。
     */
    private boolean tenantIsolation = false;

    /**
     * 未知值四态。单值 NULL 写入 null，不是空串。
     */
    public enum UnknownValuePolicy {

        /**
         * 保留原值
         */
        KEEP_VALUE,

        /**
         * 单值置 null
         */
        NULL,

        /**
         * 置空串
         */
        EMPTY,

        /**
         * 占位文案
         */
        PLACEHOLDER
    }
}
