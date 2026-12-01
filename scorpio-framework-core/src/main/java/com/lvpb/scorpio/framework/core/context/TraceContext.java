package com.lvpb.scorpio.framework.core.context;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 链路追踪上下文（TraceId ThreadLocal）
 *
 * <p>traceId 单一概念（废 requestId 双概念）。生成规则（Q-F1-01）：</p>
 * <ul>
 *   <li>Web：web 模块 TraceFilter 入口生成（或透传 X-Request-Id），写 MDC + 响应头</li>
 *   <li>非 Web：谁开执行边界谁签发（job/mq/异步入口），Snapshot 透传</li>
 *   <li>缺失：允许 null，<b>本类不自动编造</b></li>
 * </ul>
 *
 * <p>写 API 标注 {@link FrameworkInternal}，仅 web 的 TraceFilter、job 执行器、
 * mq 消费者等框架模块（ArchUnit 白名单）可调用；业务代码禁止写入。</p>
 *
 * @author lvpb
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
        if (ObjectUtil.isNull(traceId)) {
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
