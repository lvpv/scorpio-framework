package com.lvpb.scorpio.framework.log.delivery;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;

/**
 * 同步投递器（SYNC：业务线程直写 Store）。
 *
 * <p><b>同事务审计语义</b>：调用方事务内直写，Store 失败异常透传
 * （审计失败业务失败——契约明示"失败可阻断业务"，注解显式声明
 * SYNC 即接受此代价）。切面侧对业务异常与投递异常做 addSuppressed
 * 归并（不覆盖原始业务异常）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class SyncDelivery implements LogDelivery {

    private final LogStore store;

    /**
     * 构造注入。
     *
     * @param store 存储实现（装配层保证在场——Store 缺席时本 Bean 不装配）
     */
    public SyncDelivery(LogStore store) {
        this.store = store;
    }

    /**
     * 返回模式。
     *
     * @return 结果
     */
    @Override
    public LogDeliveryMode mode() {
        return LogDeliveryMode.SYNC;
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(OperationLogEntry entry) {
        store.saveOperation(entry);
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(LoginLogEntry entry) {
        store.saveLogin(entry);
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(SecurityLogEntry entry) {
        store.saveSecurity(entry);
    }
}
