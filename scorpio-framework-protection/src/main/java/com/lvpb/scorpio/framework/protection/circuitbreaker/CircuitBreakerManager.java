package com.lvpb.scorpio.framework.protection.circuitbreaker;

import cn.hutool.core.util.ObjectUtil;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RSemaphore;
import org.redisson.api.RedissonClient;

import java.time.Duration;

/**
 * 熔断管理器（29 号 outbound Q9——25 号"五能力"熔断位的补课实现）
 *
 * <p><b>状态机</b>：CLOSED →（连续失败 N 次）→ OPEN →（冷却 T 后）→ HALF_OPEN
 * →（探测成功）→ CLOSED /（再失败）→ OPEN。<b>跨实例态</b>：计数与状态存
 * Redis——多实例共享熔断视图（外部系统挂了所有实例一起开——修 forge 单机
 * 态"各熔各的"问题 4）；Redis 缺席降级本地态（保护自身线程池的底线仍有效）。</p>
 *
 * <p><b>计数语义</b>（29 号 Q9）：熔断/超时/连接失败计失败；4xx 业务性拒绝不计
 * ——由调用方按结果类型调 record。</p>
 *
 * @author lvpb
 */
@Slf4j
public class CircuitBreakerManager {

    private static final String STATE_KEY_PREFIX = "scorpio:protection:cb:state:";
    private static final String FAIL_COUNT_KEY_PREFIX = "scorpio:protection:cb:fails:";
    private static final String PROBE_PERMIT_KEY_PREFIX = "scorpio:protection:cb:probe:";

    /**
     * 熔断状态（跨实例存 Redis 的字符串值）
     */
    static final String STATE_CLOSED = "CLOSED";
    static final String STATE_OPEN = "OPEN";

    private final @Nullable RedissonClient redisson;
    private final int failureThreshold;
    private final Duration openDuration;

    /**
     * 构造注入。
     *
     * @param redisson         Redisson（可空——缺席降级本地态）
     * @param failureThreshold 连续失败阈值（OPEN 触发线）
     * @param openDuration     OPEN 冷却时长（HALF_OPEN 探测窗）
     */
    public CircuitBreakerManager(@Nullable RedissonClient redisson,
                                 int failureThreshold, Duration openDuration) {
        this.redisson = redisson;
        this.failureThreshold = failureThreshold;
        this.openDuration = openDuration;
    }

    /**
     * 放行判定（请求前调——CLOSED/HALF_OPEN 放行、OPEN 快速拒绝）。
     *
     * <p>HALF_OPEN 语义：冷却期满后首个请求获探测许可（RSemaphore 单许可），
     * 探测期间其余请求按 OPEN 拒（半开限流探测）；无 Redis 时用本地时间戳判定。</p>
     *
     * @param key 熔断键（如 scene）
     * @return true 放行；false 熔断中
     */
    public boolean tryAcquire(String key) {
        if (ObjectUtil.isNull(redisson)) {
            return localTryAcquire(key);
        }
        String state = redisson.<String>getBucket(STATE_KEY_PREFIX + key).get();
        if (!STATE_OPEN.equals(state)) {
            return true;
        }
        // P1-33 修复：OPEN 态半开探测——trySetPermits 幂等初始化单许可
        // （首个调用设置成功，探测者 acquire 走后许可归零；后续请求 trySetPermits
        // 返回 false 不动存量 → tryAcquire false 拒绝——半开限流语义成立）。
        // 此前信号量从未初始化，tryAcquire 恒 false：OPEN 期间探测分支是死代码，
        // 冷却期满后 state 过期消失直接全量放行——外部目标恢复期面临恢复风暴。
        RSemaphore probe = redisson.getSemaphore(PROBE_PERMIT_KEY_PREFIX + key);
        probe.trySetPermits(1);
        return probe.tryAcquire();
    }

    /**
     * 记录成功（HALF_OPEN 探测成功 → CLOSED；常规清失败计数）。
     *
     * @param key 熔断键
     */
    public void recordSuccess(String key) {
        if (ObjectUtil.isNull(redisson)) {
            LOCAL_OPEN_UNTIL.remove(key);
            return;
        }
        redisson.getBucket(STATE_KEY_PREFIX + key).set(STATE_CLOSED);
        redisson.getAtomicLong(FAIL_COUNT_KEY_PREFIX + key).set(0);
        // P1-33 修复：探测结束直接删除信号量（不 release——release 对不存在键
        // 会凭空创建许可，与 expire(0) 两步间存在毫秒级竞态窗口使 OPEN 态请求被放行）
        redisson.getSemaphore(PROBE_PERMIT_KEY_PREFIX + key).delete();
    }

    /**
     * 记录失败（连续达阈值 → OPEN 置冷却窗）。
     *
     * @param key 熔断键
     */
    public void recordFailure(String key) {
        if (ObjectUtil.isNull(redisson)) {
            localRecordFailure(key);
            return;
        }
        RAtomicLong fails = redisson.getAtomicLong(FAIL_COUNT_KEY_PREFIX + key);
        long count = fails.incrementAndGet();
        if (count >= failureThreshold) {
            redisson.getBucket(STATE_KEY_PREFIX + key).set(STATE_OPEN, openDuration);
            fails.set(0);
            log.warn("[scorpio] protection 熔断开启（key: {} | 阈值 {} 次 | 冷却 {}s）",
                    key, failureThreshold, openDuration.toSeconds());
        }
    }

    // ==================== Redis 缺席的本地降级态 ====================

    private static final java.util.Map<String, Long> LOCAL_OPEN_UNTIL = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String, Integer> LOCAL_FAILS = new java.util.concurrent.ConcurrentHashMap<>();

    private boolean localTryAcquire(String key) {
        Long openUntil = LOCAL_OPEN_UNTIL.get(key);
        return ObjectUtil.isNull(openUntil) || System.currentTimeMillis() > openUntil;
    }

    private void localRecordFailure(String key) {
        int count = LOCAL_FAILS.merge(key, 1, Integer::sum);
        if (count >= failureThreshold) {
            LOCAL_OPEN_UNTIL.put(key, System.currentTimeMillis() + openDuration.toMillis());
            LOCAL_FAILS.remove(key);
            log.warn("[scorpio] protection 熔断开启[本地降级态]（key: {}）", key);
        }
    }
}
