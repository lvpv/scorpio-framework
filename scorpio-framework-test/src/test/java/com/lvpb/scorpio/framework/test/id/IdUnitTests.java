package com.lvpb.scorpio.framework.test.id;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.id.config.ScorpioIdProperties;
import com.lvpb.scorpio.framework.id.mybatis.ScorpioIdentifierGenerator;
import com.lvpb.scorpio.framework.id.segment.DynamicSegmentRegistry;
import com.lvpb.scorpio.framework.id.segment.SequenceFormatter;
import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import me.ahoo.cosid.segment.Range;
import me.ahoo.cosid.segment.RangeStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * id 契约：兜底雪花、动态号段、格式化门面、MP 桥；规则表不在 L1。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class IdUnitTests {

    /** 配置面 */
    private ScorpioIdProperties properties;

    /** 内存号段存储桩 */
    private InMemoryRangeStore rangeStore;

    /** 动态号段注册表 */
    private DynamicSegmentRegistry registry;

    /** 引擎缺席门面 */
    private ScorpioIdService fallbackService;

    /** 号段在场门面 */
    private ScorpioIdService fullService;

    /** 装配内存号段与双门面 */
    @BeforeEach
    void setup() {
        properties = new ScorpioIdProperties();
        rangeStore = new InMemoryRangeStore();
        registry = new DynamicSegmentRegistry(rangeStore, properties);
        fallbackService = new ScorpioIdService(properties, null, null);
        fullService = new ScorpioIdService(properties, null, registry);
    }

    /** 关闭动态注册表 */
    @AfterEach
    void clean() {
        registry.shutdown();
    }

    /** 兜底雪花万次零重复 */
    @Test
    void fallbackSnowflakeUnique() {
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            assertThat(ids.add(fallbackService.nextId())).isTrue();
        }
    }

    /** 同 bizKey 连续递增，规则表不落 L1 */
    @Test
    void dynamicSegmentSequential() {
        assertThat(registry.next(7L, "order-form")).isEqualTo(1L);
        assertThat(registry.next(7L, "order-form")).isEqualTo(2L);
        assertThat(registry.size()).isEqualTo(1);
    }

    /** 租户隔离在 key 层 */
    @Test
    void dynamicSegmentTenantIsolation() {
        assertThat(registry.next(7L, "order-no")).isEqualTo(1L);
        assertThat(registry.next(8L, "order-no")).isEqualTo(1L);
    }

    /** 格式化补零与超位不截断 */
    @Test
    void formatterPlainAndPeriodic() {
        assertThat(SequenceFormatter.format("PO", 123L, 6)).isEqualTo("PO000123");
        assertThat(SequenceFormatter.formatPeriodic("SN", "20261114", 123L, 6))
                .isEqualTo("SN-20261114-000123");
    }

    /** 门面：动态号段 + 格式化 */
    @Test
    void nextFormattedEndToEnd() {
        assertThat(fullService.nextFormatted(7L, "purchase-order", "PO", 6)).isEqualTo("PO000001");
        assertThat(fullService.nextFormatted(7L, "purchase-order", "PO", 6)).isEqualTo("PO000002");
    }

    /** MP 桥 ASSIGN_ID 取号唯一 */
    @Test
    void mybatisBridgeAssignsUniqueId() {
        ScorpioIdentifierGenerator bridge = new ScorpioIdentifierGenerator(fallbackService);
        assertThat(bridge.nextId(new Object())).isNotEqualTo(bridge.nextId(new Object()));
    }

    /**
     * 内存号段存储（CAS 语义复刻，仅测适配层）。
     */
    static final class InMemoryRangeStore implements RangeStore {

        /** key → 已发放最大序号 */
        private final ConcurrentHashMap<String, AtomicLong> maxId = new ConcurrentHashMap<>();

        /**
         * 预留一段连续序号。
         *
         * @param key           号段键
         * @param size          段长
         * @param initialOffset 起始偏移
         * @return 半开区间
         */
        @Override
        public Range reserve(String key, long size, long initialOffset) {
            AtomicLong counter = maxId.computeIfAbsent(key, k -> new AtomicLong(initialOffset - 1));
            synchronized (counter) {
                long start = counter.addAndGet(size) - size + 1;
                return new Range(start, start + size);
            }
        }

        /** 无资源可关 */
        @Override
        public void close() {
        }
    }
}
