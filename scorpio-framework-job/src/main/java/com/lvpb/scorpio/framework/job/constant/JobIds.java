package com.lvpb.scorpio.framework.job.constant;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 任务/日志主键。避免 hutool Snowflake 在受限环境解析本机地址失败。
 *
 * @author lvpb
 * @since 2026-12-14
 */
public final class JobIds {

    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() << 10);

    private JobIds() {
    }

    /**
     * @return 正 long 主键
     */
    public static long next() {
        long mixed = SEQ.incrementAndGet() ^ (UUID.randomUUID().getMostSignificantBits() >>> 16);
        return mixed == Long.MIN_VALUE ? 1L : Math.abs(mixed);
    }
}
