package com.lvpb.scorpio.framework.protection.ratelimit;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateLimiterConfig;
import org.redisson.api.RateIntervalUnit;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;

import java.time.Duration;

/**
 * 限流门面（25 号 Q6——编程式消费面 + 双坑治理）
 *
 * <p>消费方：@RateLimit 切面（注解面）/ TokenController 自防护（批 3 回补）/
 * openapi 网关将来编程消费（L3）。</p>
 *
 * <p><b>桶治理</b>：setRate 直接覆盖（41 号遗留⑥修复——原 trySetRate 仅
 * 首次生效使运行期收紧永不生效）→ 每次补 expire(window×4)——动态桶
 * （#ip）空闲消亡、静态桶数量=方法数有界。</p>
 *
 * <p><b>fail-closed</b>：Redis 异常 → 503 拒绝（Q6 裁决——Redis 命脉推理链）。</p>
 *
 * @author lvpb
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
        if (ObjectUtil.isNull(redisson)) {
            // fail-closed：限流不可用即拒绝（Q6 矩阵——不给病流量放行）
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        try {
            RRateLimiter limiter = redisson.getRateLimiter(bucketKey);
            // 41 号遗留⑥（三B-P2）：收紧滞后 fail-open——原 trySetRate 仅首次
            // 生效，运行期调小 permits/window（策略收紧）后旧桶仍按旧参数放行。
            // 修法（两步）：①trySetRate 先试（桶缺席时创建，返回 true）；
            // ②返回 false（桶已在）时读 getConfig() 对比当前参数——有变化才
            // setRate 覆盖（Redisson setRate 重置桶状态并全节点生效，收紧/
            // 调松立即生效）。参数未变时绝不 setRate——setRate 会重置已消费
            // 额度（同参数反复 set = 限流失效无限放行，本批回归实测暴露）。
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
     * 桶参数变化判定（41 号遗留⑥修复辅助——setRate 门控）。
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
