package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 链路 traceId（ThreadLocal）。标识只有 traceId。
 *
 * <p>Web 由 TraceFilter 生成，或透传 {@code X-Request-Id}。非 Web 由 job、mq、异步入口签发。
 * 未签发时为 null，本类不自动生成。写入方法标 {@link FrameworkInternal}，业务代码不要写。</p>
 *
 * <p>ThreadLocal 读写是每请求热路径，判空保留 {@code == null}，避免包装调用。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TraceContext {

    /**
     * traceId 持有器
     */
    private static final ThreadLocal<String> TRACE_ID_HOLDER = new ThreadLocal<>();

    /**
     * 当前 traceId；未签发时为 null（允许 null，不自动编造）。
     *
     * @return traceId 或 null
     */
    public static @Nullable String getTraceId() {
        return TRACE_ID_HOLDER.get();
    }

    /**
     * 签发/透传 traceId（框架内部：web TraceFilter / job / mq 入口）。
     *
     * @param traceId traceId；null 等同清除
     */
    @FrameworkInternal("仅框架模块入口（web TraceFilter / job / mq）调用，业务代码禁止写入")
    public static void setTraceId(@Nullable String traceId) {
        doWrite(traceId);
    }

    /**
     * 清除当前线程 traceId（框架内部：请求出口/执行边界收尾）。
     */
    @FrameworkInternal("仅框架模块（web/job/mq/executor）收尾调用")
    public static void clear() {
        doClear();
    }

    /**
     * 写入 traceId（包私有原子操作，供 ContextScope 恢复用）。
     */
    static void doWrite(String traceId) {
        if (traceId == null) {
            doClear();
            return;
        }
        TRACE_ID_HOLDER.set(traceId);
    }

    /**
     * 清除 traceId（包私有原子操作）。
     */
    static void doClear() {
        TRACE_ID_HOLDER.remove();
    }
}
