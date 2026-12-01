package com.lvpb.scorpio.framework.job.execute;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.protection.lock.LockManager;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * 任务并发护栏（30 号 Q6 第二道防线——跨节点 SKIP_IF_RUNNING）。
 *
 * <p>第一道是 @DisallowConcurrentExecution（节点内免费）；本护栏管集群维度：
 * tryLock(0) 抢不到=他节点在跑→记 SKIPPED。Redis 缺席（LockManager 降级本地）
 * 语义：本地锁仍防本节点重入——跨节点退化为可能并行（记录在案的可接受降级）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class JobConcurrentGuard {

    private final @Nullable LockManager lockManager;

    /**
     * 构造注入。
     *
     * @param lockManager protection 锁门面（可空——缺席仅节点内防线）
     */
    public JobConcurrentGuard(@Nullable LockManager lockManager) {
        this.lockManager = lockManager;
    }

    /**
     * 进闸（tryLock(0)——抢不到即有并发）。
     *
     * @param jobConfigId 任务配置 ID
     * @param tenantId    租户
     * @return true 获得执行权；false 他节点在跑（记 SKIPPED）
     */
    public boolean tryAcquire(Long jobConfigId, Long tenantId) {
        if (ObjectUtil.isNull(lockManager)) {
            return true;  // 锁缺席降级：不阻断（SKIPPED 语义让位于可用性——记录在案）
        }
        try {
            return lockManager.tryLock(lockKey(jobConfigId, tenantId), java.time.Duration.ZERO);
        } catch (Exception e) {
            log.warn("[scorpio][job] 并发锁异常按获得处理（fail-safe）: {}", e.getMessage());
            return true;
        }
    }

    /**
     * 出闸。
     *
     * @param jobConfigId 任务配置 ID
     * @param tenantId    租户
     */
    public void release(Long jobConfigId, Long tenantId) {
        if (ObjectUtil.isNull(lockManager)) {
            return;
        }
        try {
            lockManager.unlock(lockKey(jobConfigId, tenantId));
        } catch (Exception e) {
            log.warn("[scorpio][job] 并发锁释放异常（watchdog 兜）: {}", e.getMessage());
        }
    }

    private String lockKey(Long jobConfigId, Long tenantId) {
        return JobConstants.CONCURRENT_LOCK_PREFIX + tenantId + ":" + jobConfigId;
    }
}
