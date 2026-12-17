package com.lvpb.scorpio.framework.protection.ratelimit;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateLimiterConfig;
import org.redisson.api.RateIntervalUnit;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.Objects;

/**
 * 限流门面，供注解切面和编程调用使用。
 *
 * <p>额度或窗口变化时覆盖桶配置，并按窗口的四倍设置过期，让空闲桶消失。</p>
 *
 * <p>Redis 异常时拒绝请求。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class RateLimitService {

    /**
     * 桶空闲过期倍数（window×4——覆盖突发窗口后空闲桶自动消亡）
     */
    private static final int IDLE_BUCKET_MULTIPLIER = 4;

    private final @Nullable RedissonClient redisson;

    /**
     * 构造注入。
     *
     * @param redisson Redisson（可空——缺席时限流不可用，fail-closed 拒绝）
     */
    public RateLimitService(@Nullable RedissonClient redisson) {
        this.redisson = redisson;
    }

    /**
     * 尝试获取许可（全实例共享计数——OVERALL 令牌桶）。
     *
     * @param bucketKey  桶键（调用方拼完整——注解面经 digest，编程面直给）
     * @param permits   窗口内次数
     * @param window    窗口
     * @return true 获取成功；false 超限
     */
    public boolean tryAcquire(String bucketKey, int permits, Duration window) {
        if (Objects.isNull(redisson)) {
            // fail-closed：限流不可用即拒绝（不给病流量放行）
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        try {
            RRateLimiter limiter = redisson.getRateLimiter(bucketKey);
            // 桶已存在且额度或窗口变了才覆盖；参数未变时不重置已消费额度。
            boolean created = limiter.trySetRate(RateType.OVERALL, permits,
                    window.toMillis(), RateIntervalUnit.MILLISECONDS);
            if (!created && rateConfigChanged(limiter, permits, window)) {
                limiter.setRate(RateType.OVERALL, permits,
                        window.toMillis(), RateIntervalUnit.MILLISECONDS);
            }
            limiter.expire(window.multipliedBy(IDLE_BUCKET_MULTIPLIER));
            return limiter.tryAcquire();
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
    }

    /**
     * 桶参数变化判定。
     *
     * <p>读 Redisson 桶当前配置与目标参数对比；读取异常（桶刚过期被删等
     * 竞态）按"未变化"处理——下次调用 trySetRate 重建，不影响正确性。</p>
     *
     * @param limiter 限流桶
     * @param permits 目标速率
     * @param window  目标窗口
     * @return true=参数有变化需 setRate 覆盖
     */
    private boolean rateConfigChanged(RRateLimiter limiter, int permits, Duration window) {
        try {
            RateLimiterConfig config = limiter.getConfig();
            return config.getRate() != permits
                    || config.getRateInterval() != window.toMillis();
        } catch (Exception e) {
            return false;
        }
    }
}