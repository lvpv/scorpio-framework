package com.lvpb.scorpio.framework.core.context;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 上下文快照（User/Tenant/Request/ExecutionIdentity/traceId 五合一捕获）
 *
 * <p>纯 ThreadLocal 操作，<b>不依赖 Spring</b>，可脱离容器使用。典型用途：</p>
 * <ul>
 *   <li>异步任务上下文透传：提交前 {@link #capture()}，任务体首尾 open/close
 *       （ScorpioExecutors.contextAware 内建此语义）</li>
 *   <li>池化对象复用防串号：close 恢复 open 时刻的值而非清空</li>
 * </ul>
 *
 * <pre>{@code
 * ContextSnapshot snapshot = ContextSnapshot.capture();
 * executor.submit(() -> {
 *     try (ContextScope scope = snapshot.open()) {
 *         // 任务体：上下文已恢复为提交线程捕获值
 *     } // close：恢复 open 时刻的值（嵌套安全 + 池安全）
 * });
 * }</pre>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContextSnapshot {

    /**
     * 用户快照（可 null）
     */
    private final @Nullable UserInfo user;

    /**
     * 租户 ID（可 null）
     */
    private final @Nullable Long tenantId;

    /**
     * 租户忽略态
     */
    private final boolean tenantIgnore;

    /**
     * 请求信息（可 null）
     */
    private final @Nullable RequestInfo requestInfo;

    /**
     * 执行身份（可 null）
     */
    private final @Nullable ExecutionIdentity executionIdentity;

    /**
     * 链路追踪 ID（可 null，允许缺失不编造）
     */
    private final @Nullable String traceId;

    /**
     * 捕获当前线程全部上下文成不可变快照。
     *
     * @return 上下文快照
     */
    public static ContextSnapshot capture() {
        return new ContextSnapshot(
                UserContext.getUser(),
                TenantContext.getTenantId(),
                TenantContext.isIgnore(),
                RequestContext.getRequestInfo(),
                ExecutionIdentityContext.getIdentity(),
                TraceContext.getTraceId());
    }

    /**
     * 恢复快照值到各上下文，并记录 open 前的旧值，返回作用域。
     *
     * <p>close 时恢复 open 时刻记录的旧值（不是清空——嵌套安全 + 池安全）。</p>
     *
     * @return 上下文作用域（try-with-resources）
     */
    public ContextScope open() {
        ContextScope scope = new ContextScope();
        UserContext.doWrite(user);
        TenantContext.doWrite(tenantId);
        TenantContext.doSetIgnore(tenantIgnore);
        RequestContext.doWrite(requestInfo);
        ExecutionIdentityContext.doWrite(executionIdentity);
        TraceContext.doWrite(traceId);
        return scope;
    }
}
