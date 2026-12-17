package com.lvpb.scorpio.framework.open.idempotency;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;

/**
 * 一次幂等开始的结果：回放快照，或持有锁等待业务执行后提交。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class IdempotencyOutcome {

    private @Nullable RLock lock;
    private final @Nullable String snapshotKey;
    private final @Nullable IdempotencySnapshot replay;

    private IdempotencyOutcome(@Nullable RLock lock, @Nullable String snapshotKey,
                               @Nullable IdempotencySnapshot replay) {
        this.lock = lock;
        this.snapshotKey = snapshotKey;
        this.replay = replay;
    }

    static IdempotencyOutcome replay(IdempotencySnapshot snapshot) {
        return new IdempotencyOutcome(null, null, snapshot);
    }

    static IdempotencyOutcome proceed(RLock lock, String snapshotKey) {
        return new IdempotencyOutcome(lock, snapshotKey, null);
    }

    /**
     * 是否直接回放、不再进入业务链。
     *
     * @return true 回放
     */
    public boolean replay() {
        return Objects.nonNull(replay);
    }

    /**
     * 回放快照。
     *
     * @return 快照；非回放时 null
     */
    public @Nullable IdempotencySnapshot replaySnapshot() {
        return replay;
    }

    /**
     * 是否仍持有执行锁（提交或放弃后为 false）。
     *
     * @return true 持锁
     */
    public boolean holdingLock() {
        return Objects.nonNull(lock);
    }

    @Nullable String snapshotKey() {
        return snapshotKey;
    }

    void releaseLock() {
        RLock current = lock;
        lock = null;
        if (Objects.isNull(current)) {
            return;
        }
        try {
            if (current.isHeldByCurrentThread()) {
                current.unlock();
            }
        } catch (Exception ignored) {
            // 解锁失败不掩盖业务结果；锁有租约
        }
    }
}
