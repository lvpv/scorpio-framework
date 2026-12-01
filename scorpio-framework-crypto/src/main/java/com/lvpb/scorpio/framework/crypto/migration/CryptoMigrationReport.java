package com.lvpb.scorpio.framework.crypto.migration;

import com.lvpb.scorpio.framework.crypto.persistence.PersistentCiphertext;

import java.util.concurrent.atomic.LongAdder;

/**
 * 密文迁移报告（23 号 Q4 骨架——canRetireLegacy 复用 forge 语义）
 *
 * <p><b>计数语义</b>：total 覆盖全部处理值；格式桶 = 当前仍处于该形态的值
 * （execute 成功迁移的值计 migrated 不再计 legacy——盘点与终态判断一致）。</p>
 *
 * <p><b>{@link #canRetireLegacy()}</b>：legacy/staleKey/unknown/failed 全零才为 true
 * ——即全库只剩 ACTIVE/EMPTY，可安全关闭 legacy-read（退役明文透传通道）。</p>
 *
 * <p>线程安全（LongAdder——业务并行分片盘点安全）。</p>
 *
 * @author lvpb
 */
public class CryptoMigrationReport {

    /**
     * 总处理值数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder total = new LongAdder();
    /**
     * 空值数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder empty = new LongAdder();
    /**
     * 非 FPC1 值数（存量明文/旧密文——未退役前 >0）（线程安全累加——业务并行分片安全）
     */
    private final LongAdder legacy = new LongAdder();
    /**
     * 当前版本密文数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder active = new LongAdder();
    /**
     * 轮换后未迁移数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder staleKey = new LongAdder();
    /**
     * 格式非法数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder unknown = new LongAdder();
    /**
     * 本次迁移成功数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder migrated = new LongAdder();
    /**
     * 本次失败数（线程安全累加——业务并行分片安全）
     */
    private final LongAdder failed = new LongAdder();

    /**
     * 计入一个分类值（inventory/execute 的未变更值）。
     *
     * @param format 分类
     */
    public void record(PersistentCiphertext.Format format) {
        total.increment();
        switch (format) {
            case EMPTY -> empty.increment();
            case LEGACY -> legacy.increment();
            case ACTIVE -> active.increment();
            case STALE_KEY -> staleKey.increment();
            case UNKNOWN -> unknown.increment();
        }
    }

    /**
     * 计入一次成功迁移（值已从 LEGACY/STALE 变为当前版本）。
     */
    public void recordMigrated() {
        total.increment();
        migrated.increment();
    }

    /**
     * 计入一次失败（解密/重加密异常——值保持原形态）。
     */
    public void recordFailed() {
        total.increment();
        failed.increment();
    }

    /**
     * 是否可退役 legacy 读取（legacy/staleKey/unknown/failed 全零——
     * 全库只剩 ACTIVE/EMPTY，关 legacy-read 即 fail-closed 终态）。
     *
     * @return true 可退役
     */
    public boolean canRetireLegacy() {
        return legacy.sum() == 0 && staleKey.sum() == 0 && unknown.sum() == 0 && failed.sum() == 0;
    }

    /**
     * 只读快照（业务管理端呈现/日志——避免直接暴露累加器）。
     *
     * @return 各计数当前值
     */
    public Snapshot snapshot() {
        return new Snapshot(total.sum(), empty.sum(), legacy.sum(), active.sum(),
                staleKey.sum(), unknown.sum(), migrated.sum(), failed.sum());
    }

    /**
     * 快照描述（日志直出）。
     * @return 计数概览
     */
    @Override
    public String toString() {
        return snapshot().toString();
    }

    /**
     * 报告快照（不可变——JSON 直出）
     *
     * @param total    总处理值数
     * @param empty    空值数
     * @param legacy   非 FPC1 值数（存量明文/旧密文——未退役前 >0）
     * @param active   当前版本密文数
     * @param staleKey 轮换后未迁移数
     * @param unknown  格式非法数
     * @param migrated 本次迁移成功数
     * @param failed   本次失败数
     */
    public record Snapshot(
            long total,
            long empty,
            long legacy,
            long active,
            long staleKey,
            long unknown,
            long migrated,
            long failed) {
    }
}
