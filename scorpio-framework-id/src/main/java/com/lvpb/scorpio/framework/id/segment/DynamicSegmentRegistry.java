package com.lvpb.scorpio.framework.id.segment;

import cn.hutool.core.util.StrUtil;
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
 * 动态号段注册表（37 号修订版核心增值——动态 bizKey 懒构造）。
 *
 * <p><b>实证通道</b>（反编译 cosid-core-5.0.0）：SegmentGenerator /
 * PeriodicSegmentGenerator 的构造器 public 且 reserve key 完全由调用方
 * 拼装——绕过 CosIdRuntime 启动期冻结表（D17），运行期直接 new。
 * 低代码表单的流水号字段是运行期动态出现的（设计器随时加字段），本注册表
 * 以 {@code computeIfAbsent} 懒构造承载该动态性。</p>
 *
 * <p><b>租户隔离在 key 层</b>：key = {@code scorpio:seq:{tenantId}:{bizKey}}
 * （周期场景追加 period 段）——RangeStore 的存储端 CAS（S1 不变式）保证
 * 同 key 区间不重叠，跨租户/跨 bizKey 天然隔离。</p>
 *
 * <p><b>生命周期代价声明</b>（37 号修订版）：直接 new 的 generator 不在
 * runtime 生命周期内（不参与 close 报告最后时间戳）——号段生成器无租约
 * 语义，泄漏代价仅待补充 Future 与队列对象（无唯一性风险）；本注册表自建
 * shutdown 清理。</p>
 *
 * @author lvpb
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
        // 41 号遗留⑥（三A-P2）注：本方法在 computeIfAbsent 的映射函数内调用，
        // ConcurrentHashMap 保证同 key 的创建互斥——非原子点在"不同 key 并发
        // 首创建成批涌入"：size() 读数竞争可能放行略超上限的生成器（软上限
        // 语义——租户键规模治理而非硬安全边界，可接受；上限兜底仍有效：
        // 超出的少量生成器在下一次检查点被拒）。
        if (size() >= properties.getDynamicRegistryMaxSize()) {
            throw new IllegalStateException("动态号段注册表超上限: "
                    + properties.getDynamicRegistryMaxSize()
                    + "（scorpio.id.dynamic-registry-max-size 可调）");
        }
    }

    /**
     * 停机守卫（41 号遗留⑥ 三A-P2：shutdown 后 computeIfAbsent 再进会拿
     * 已 close 的生成器取号——CosId 生成器 close 后 generate 行为未定义
     * （可能 NPE/可能返回脏值）。停机即拒绝：调用方 fail-fast 得到明确
     * 异常优于静默脏号）。
     */
    private void assertNotShutdown() {
        if (shutdown.get()) {
            throw new IllegalStateException("动态号段注册表已停机——拒绝取号"
                    + "（容器停机中，请勿再调用 generate）");
        }
    }
}
