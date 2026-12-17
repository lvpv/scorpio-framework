package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;

/**
 * 上下文作用域（{@link ContextSnapshot#open()} 的恢复句柄）
 *
 * <p>构造即记录 open 时刻各上下文的旧值；{@link #close()} 将旧值<b>逐项恢复</b>
 * ——不是清空：池化线程复用时不残留上一次任务的数据，嵌套 open/close 逐层还原。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@FrameworkInternal("由 ContextSnapshot.open() 创建，业务代码不应自行构造")
public final class ContextScope implements AutoCloseable {

    /**
     * open 时刻的用户快照
     */
    private final UserInfo prevUser;

    /**
     * open 时刻的租户 ID
     */
    private final Long prevTenantId;

    /**
     * open 时刻的租户忽略态
     */
    private final boolean prevTenantIgnore;

    /**
     * open 时刻的请求信息
     */
    private final RequestInfo prevRequestInfo;

    /**
     * open 时刻的执行身份
     */
    private final ExecutionIdentity prevExecutionIdentity;

    /**
     * open 时刻的 traceId
     */
    private final String prevTraceId;

    /**
     * 记录当前（open 前）全部上下文值。
     */
    ContextScope() {
        this.prevUser = UserContext.getUser();
        this.prevTenantId = TenantContext.getTenantId();
        this.prevTenantIgnore = TenantContext.isIgnore();
        this.prevRequestInfo = RequestContext.getRequestInfo();
        this.prevExecutionIdentity = ExecutionIdentityContext.getIdentity();
        this.prevTraceId = TraceContext.getTraceId();
    }

    /**
     * 恢复 open 时刻记录的旧值（逐项原值恢复，null 即清除）。
     */
    @Override
    public void close() {
        UserContext.doWrite(prevUser);
        TenantContext.doWrite(prevTenantId);
        TenantContext.doSetIgnore(prevTenantIgnore);
        RequestContext.doWrite(prevRequestInfo);
        ExecutionIdentityContext.doWrite(prevExecutionIdentity);
        TraceContext.doWrite(prevTraceId);
    }
}
