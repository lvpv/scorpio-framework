package com.lvpb.scorpio.framework.open.constant;

/**
 * open 模块常量（28 号规格——key 空间与协议契约的单一事实源）
 *
 * @author lvpb
 */
public final class OpenConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.open";

    /**
     * 幂等快照 key 前缀（appId 维度隔离——28 号 Q4）
     */
    public static final String IDEMPOTENCY_KEY_PREFIX = "scorpio:open:idem:";

    /**
     * 调用方配额限流 key 前缀（28 号 Q5——RateLimitService 维度键）
     */
    public static final String RATE_LIMIT_KEY_PREFIX = "scorpio:open:ratelimit:";

    /**
     * 幂等键请求头（业界契约——Stripe/GitHub 同款）
     */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /**
     * 审计日志前缀（slf4j 双轨之日志轨）
     */
    public static final String AUDIT_LOG_PREFIX = "[scorpio][open-audit]";

    /**
     * appId 请求属性键（Filter 建立凭据身份后存——幂等切面经 RequestContextHolder 消费）
     */
    public static final String APP_ID_ATTRIBUTE = "scorpio.open.appId";

    /**
     * 合成后生效参数的请求属性键（Filter 建、幂等切面消费——运行态传递）
     */
    public static final String RESOLVED_ATTRIBUTE = "scorpio.open.resolved";

    /**
     * open 编排 Filter 顺序（28 号 Q7——policy 40 之后、protection body 缓存 100 之前）
     */
    public static final int FILTER_ORDER = org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 45;

    private OpenConstants() {
    }
}
