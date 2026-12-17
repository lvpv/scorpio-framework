package com.lvpb.scorpio.framework.log.delivery;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 投递路由纯契约（DEFAULT 解析 + 缺席降级序）。
 *
 * <p>供 {@link LogDeliveryRouter} 与契约测试共用，避免路由规则只活在实现细节里。</p>
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class LogDeliveryContract {

    private LogDeliveryContract() {
    }

    /**
     * 解析有效投递模式：{@code DEFAULT} → 配置缺省，其余原样。
     *
     * @param requested    注解/调用方声明
     * @param defaultMode  配置面 operation.default-delivery
     * @return 实际模式（不为 DEFAULT）
     */
    @NonNull
    public static LogDeliveryMode resolveMode(
            @NonNull LogDeliveryMode requested, @NonNull LogDeliveryMode defaultMode) {
        return requested == LogDeliveryMode.DEFAULT ? defaultMode : requested;
    }

    /**
     * 目标模式缺席时的降级选取：优先 ASYNC，再任意在场实现。
     *
     * @param deliveries 在场投递器表
     * @return 降级投递器；全空返回 null
     */
    @Nullable
    public static LogDelivery selectFallback(@NonNull Map<LogDeliveryMode, LogDelivery> deliveries) {
        LogDelivery async = deliveries.get(LogDeliveryMode.ASYNC);
        if (Objects.nonNull(async)) {
            return async;
        }
        return deliveries.values().stream().findFirst().orElse(null);
    }
}
