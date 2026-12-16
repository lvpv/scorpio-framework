package com.lvpb.scorpio.framework.id.service;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 进程内雪花兜底（S-Degrade）：不依赖 MyBatis-Plus，单实例安全。
 *
 * @author lvpb
 * @since 2026-11-27
 */
final class ProcessLocalSnowflake {

    /** 起始纪元（与常见雪花实现同量级，便于对比） */
    private static final long EPOCH = 1_288_834_974_657L;

    /** 机器位 */
    private static final long WORKER_BITS = 5L;

    /** 数据中心位 */
    private static final long DATACENTER_BITS = 5L;

    /** 序列位 */
    private static final long SEQUENCE_BITS = 12L;

    /** 机器位移 */
    private static final long WORKER_SHIFT = SEQUENCE_BITS;

    /** 数据中心位移 */
    private static final long DATACENTER_SHIFT = SEQUENCE_BITS + WORKER_BITS;

    /** 时间戳位移 */
    private static final long TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_BITS + DATACENTER_BITS;

    /** 序列掩码 */
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);

    /** workerId */
    private final long workerId;

    /** datacenterId */
    private final long datacenterId;

    /** 同毫秒序列 */
    private long sequence;

    /** 上次毫秒 */
    private long lastTimestamp = -1L;

    /**
     * 用随机 worker/datacenter 构造（单进程内足够）。
     */
    ProcessLocalSnowflake() {
        this.workerId = ThreadLocalRandom.current().nextLong(0, 1L << WORKER_BITS);
        this.datacenterId = ThreadLocalRandom.current().nextLong(0, 1L << DATACENTER_BITS);
    }

    long workerId() {
        return workerId;
    }

    long datacenterId() {
        return datacenterId;
    }

    /**
     * 取下一个 ID。
     *
     * @return 63 位雪花
     */
    synchronized long nextId() {
        long timestamp = System.currentTimeMillis();
        if (timestamp < lastTimestamp) {
            timestamp = waitUntil(lastTimestamp);
        }
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0L) {
                timestamp = waitUntil(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH) << TIMESTAMP_SHIFT)
                | (datacenterId << DATACENTER_SHIFT)
                | (workerId << WORKER_SHIFT)
                | sequence;
    }

    /**
     * 等到目标毫秒之后。
     *
     * @param last 上次毫秒
     * @return 新毫秒
     */
    private static long waitUntil(long last) {
        long timestamp = System.currentTimeMillis();
        while (timestamp <= last) {
            timestamp = System.currentTimeMillis();
        }
        return timestamp;
    }
}
