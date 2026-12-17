package com.lvpb.scorpio.framework.cache.aop;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 缓存事务联动（写时序 afterCommit 双保险）
 *
 * <p><b>语义</b>：事务活跃注册 afterCommit（提交后执行——回滚不写/不清，DB 未变
 * 缓存本就正确）；无事务立即执行。非"缓存参与事务"（缓存无回滚概念）——只保证
 * 未提交数据不进缓存。</p>
 *
 * <p><b>失败静默</b>：afterCommit 阶段异常仅计 failures 不上抛——事务已提交，
 * 缓存动作失败不能反向破坏业务结果。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
final class CacheTransactionExecutor {

    private CacheTransactionExecutor() {
    }

    /**
     * 提交后执行（无事务直行）。
     *
     * @param action 缓存动作（写/失效）
     * @param onFailure 失败回调（计数——afterCommit 阶段异常静默）
     */
    static void afterCommit(Runnable action, Runnable onFailure) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /**
                 * 事务提交后执行缓存动作。异常交给外层失败回调。
                 */
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception e) {
                        onFailure.run();
                    }
                }
            });
        } else {
            try {
                action.run();
            } catch (Exception e) {
                onFailure.run();
            }
        }
    }
}