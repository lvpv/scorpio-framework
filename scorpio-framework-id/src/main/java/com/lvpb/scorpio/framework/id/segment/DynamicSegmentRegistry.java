package com.lvpb.scorpio.framework.id.segment;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.id.config.ScorpioIdProperties;
import com.lvpb.scorpio.framework.id.constant.IdConstants;
import com.lvpb.scorpio.framework.id.exception.IdReason;
import lombok.extern.slf4j.Slf4j;
import me.ahoo.cosid.segment.BatchPolicy;
import me.ahoo.cosid.segment.PeriodicSegmentGenerator;
import me.ahoo.cosid.segment.SegmentGenerator;
import me.ahoo.cosid.time.TimeSource;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 动态号段注册表（动态 bizKey 懒构造）。
 *
 * 低代码表单的流水号字段是运行期动态出现的（设计器随时加字段），本注册表
 * 以 {@code computeIfAbsent} 懒构造承载该动态性。</p>
 *
 * <p><b>租户隔离在 key 层</b>：key = {@code scorpio:seq:{tenantId}:{bizKey}}
 * （周期场景追加 period 段）——RangeStore 的存储端 CAS（S1 不变式）保证
 * 同 key 区间不重叠，跨租户/跨 bizKey 天然隔离。</p>
 *
 * <p><b>生命周期代价声明</b>：直接 new 的 generator 不在
 * runtime 生命周期内（不参与 close 报告最后时间戳）——号段生成器无租约
 * 语义，泄漏代价仅待补充 Future 与队列对象（无唯一性风险）；本注册表自建
 * shutdown 清理。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class DynamicSegmentRegistry {

    private final me.ahoo.cosid.segment.RangeStore rangeStore;
    private final ScorpioIdProperties properties;
    private final java.util.concurrent.atomic.AtomicBoolean shutdown =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private final ConcurrentHashMap<String, SegmentGenerator> dynamic = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PeriodicSegmentGenerator> dynamicPeriodic =
            new ConcurrentHashMap<>();
    private final ExecutorService refillExecutor;
    private final AtomicInteger threadSeq = new AtomicInteger();

    /**
     * 构造注入。
     *
     * @param rangeStore CosId RangeStore（JDBC store 的 ranges 视图）
     * @param properties 配置面（dynamic-registry-max-size）
     */
    public DynamicSegmentRegistry(me.ahoo.cosid.segment.RangeStore rangeStore,
                                  ScorpioIdProperties properties) {
        this.rangeStore = rangeStore;
        this.properties = properties;
        // 补充执行器（守护虚拟线程——CosId 缺省同款形态；数量小：每 generator 一个补充任务）
        this.refillExecutor = Executors.newThreadPerTaskExecutor(new ThreadFactory() {
            /**
             * 为号段补充任务创建虚拟线程。
             *
             * @param runnable 补充任务
             * @return 未启动的虚拟线程
             */
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = Thread.ofVirtual()
                        .name("scorpio-id-refill-" + threadSeq.incrementAndGet())
                        .unstarted(runnable);
                return thread;
            }
        });
    }

    /**
     * 下一个序号（动态 bizKey——懒构造 generator）。
     *
     * @param tenantId 租户
     * @param bizKey   业务键
     * @return 序号（从 initialOffset 起递增）
     */
    public long next(Long tenantId, String bizKey) {
        assertNotShutdown();
        String key = IdConstants.SEQUENCE_KEY_PREFIX + tenantId + ":" + bizKey;
        SegmentGenerator generator = dynamic.computeIfAbsent(key, this::createGenerator);
        return generator.generate();
    }

    /**
     * 下一个周期序号（周期重置——周期键按 Asia/Shanghai）。
     *
     * @param tenantId 租户
     * @param bizKey   业务键
     * @param period   周期（DAY/MONTH/YEAR）
     * @return 分组 ID（period + value）
     */
    public me.ahoo.cosid.GroupedId nextPeriodic(
            Long tenantId, String bizKey, me.ahoo.cosid.segment.Period period) {
        assertNotShutdown();
        String key = IdConstants.SEQUENCE_KEY_PREFIX + tenantId + ":" + bizKey + ":" + period;
        PeriodicSegmentGenerator generator = dynamicPeriodic.computeIfAbsent(key,
                k -> createPeriodicGenerator(k, period));
        return generator.generate();
    }

    /**
     * 已注册的动态 generator 数（自知日志用）。
     *
     * @return 数量
     */
    public int size() {
        return dynamic.size() + dynamicPeriodic.size();
    }

    /**
     * 停机清理（装配层 SmartLifecycle 停机时调——补齐直接 new 的生命周期缺口）。
     */
    public void shutdown() {
        shutdown.set(true);
        dynamic.values().forEach(SegmentGenerator::close);
        dynamic.clear();
        dynamicPeriodic.values().forEach(PeriodicSegmentGenerator::close);
        dynamicPeriodic.clear();
        refillExecutor.shutdown();
    }

    private SegmentGenerator createGenerator(String key) {
        assertNotShutdown();
        checkCapacity();
        log.debug("[scorpio][id] 懒构造动态号段: key={}", key);
        return new SegmentGenerator(key, key, rangeStore, BatchPolicy.DEFAULT,
                refillExecutor, TimeSource.SYSTEM, me.ahoo.cosid.observe.GeneratorListener.NOOP);
    }

    private PeriodicSegmentGenerator createPeriodicGenerator(String key,
            me.ahoo.cosid.segment.Period period) {
        assertNotShutdown();
        checkCapacity();
        log.debug("[scorpio][id] 懒构造动态周期号段: key={} period={}", key, period);
        return new PeriodicSegmentGenerator(key, key, period,
                java.time.ZoneId.of("Asia/Shanghai"), rangeStore, BatchPolicy.DEFAULT,
                me.ahoo.cosid.segment.PeriodicPolicy.DEFAULT, refillExecutor,
                TimeSource.SYSTEM, me.ahoo.cosid.observe.GeneratorListener.NOOP);
    }

    private void checkCapacity() {
        // 不同键并发创建时，数量检查是软上限，超出的少量会在下一次被拒绝。
        if (size() >= properties.getDynamicRegistryMaxSize()) {
            throw new IllegalStateException("动态号段注册表超上限: "
                    + properties.getDynamicRegistryMaxSize()
                    + "（scorpio.id.dynamic-registry-max-size 可调）");
        }
    }

    /**
     * 停机后拒绝继续发号。
     */
    private void assertNotShutdown() {
        if (shutdown.get()) {
            throw new IllegalStateException("动态号段注册表已停机——拒绝取号"
                    + "（容器停机中，请勿再调用 generate）");
        }
    }
}