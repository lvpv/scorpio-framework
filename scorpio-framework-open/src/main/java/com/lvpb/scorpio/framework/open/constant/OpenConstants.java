package com.lvpb.scorpio.framework.open.constant;

import org.springframework.util.ClassUtils;

/**
 * open 模块常量（key 空间与协议契约的单一事实源）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class OpenConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.open";

    /**
     * 幂等快照 key 前缀（appId + 方法 + 路由 + 幂等键——作用域含路由）
     */
    public static final String IDEMPOTENCY_KEY_PREFIX = "scorpio:open:idem:";

    /**
     * 调用方配额限流 key 前缀（键形 {@code scorpio:open:ratelimit:{appId}:{METHOD}:{pattern}}）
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
     * appId 请求属性键（验签成功后写入——供下游读取）
     */
    public static final String APP_ID_ATTRIBUTE = "scorpio.open.appId";

    /**
     * 合成后生效参数的请求属性键
     */
    public static final String RESOLVED_ATTRIBUTE = "scorpio.open.resolved";

    /**
     * 免签限流桶里的匿名调用方（无凭据；sign=true 不会走到这里）
     */
    public static final String ANONYMOUS_APP_ID = "anonymous";

    /**
     * auth 过滤器序类（optional——缺席时 Filter 用偏后默认序）
     */
    private static final String AUTH_FILTER_ORDERS =
            "com.lvpb.scorpio.framework.auth.constant.AuthFilterOrders";

    /**
     * open 编排 Filter 顺序：身份 Filter 之后（{@code EXECUTE_IDENTITY + 10}）。
     * auth 不在 classpath 时用 {@code HIGHEST_PRECEDENCE + 200}。
     */
    public static final int FILTER_ORDER = resolveFilterOrder();

    private OpenConstants() {
    }

    private static int resolveFilterOrder() {
        if (!ClassUtils.isPresent(AUTH_FILTER_ORDERS, OpenConstants.class.getClassLoader())) {
            return org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 200;
        }
        try {
            Class<?> type = Class.forName(AUTH_FILTER_ORDERS);
            int identity = type.getField("EXECUTE_IDENTITY").getInt(null);
            return identity + 10;
        } catch (ReflectiveOperationException ex) {
            return org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 200;
        }
    }
}
