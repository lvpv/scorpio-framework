package com.lvpb.scorpio.framework.web.filter;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 链路追踪上下文 Filter（Q-W02 / W-已5）
 *
 * <p>请求入口签发 traceId 并落到三处：{@link TraceContext}（框架上下文）、
 * {@link MDC}（日志输出，key 固定 {@code traceId}）、响应头 {@code X-Trace-Id}
 * （客户端/网关排障回显）。上游网关已携带 {@code X-Request-Id} 时优先透传
 * （同源同值，跨服务串联）；否则以 hutool fastSimpleUUID 本地签发。</p>
 *
 * <p>装配纪律：</p>
 * <ul>
 *   <li>顺序 {@link Ordered#HIGHEST_PRECEDENCE} + 10——web 内最早，
 *       保证后续 Filter/异常处理器渲染响应时 traceId 已就位</li>
 *   <li>异步 dispatch 跳过（shouldNotFilterAsyncDispatch）：async 完成后的二次
 *       dispatch 不重新签发、不清除（首次请求线程的 finally 已负责收尾，
 *       异步结果线程经 ContextSnapshot 透传，详见 core 执行器约定）</li>
 *   <li>finally 必清：MDC 与 TraceContext 双清——容器线程池复用场景下
 *       残留 traceId 会串日志/串响应，属硬性收尾纪律</li>
 * </ul>
 *
 * @author lvpb
 */
@Order(TraceContextFilter.FILTER_ORDER)
public class TraceContextFilter extends OncePerRequestFilter {

    /**
     * Filter 顺序（web 内最早，预留更外层的网关/字符编码 Filter 位）
     */
    public static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    /**
     * 上游请求 ID 头（网关/前置服务签发，命中则透传为 traceId）
     */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    /**
     * 响应回显头（客户端拿本次请求的 traceId）
     */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /**
     * MDC key（日志 pattern 中 %X{traceId} 取值；Q-W02 冻结）
     */
    public static final String MDC_TRACE_ID_KEY = "traceId";

    /**
     * 异步 dispatch 跳过：ASYNC 完成后的二次进入不重复签发（首次请求线程已签发，
     * finally 收尾一次即可；AsyncContext 完成线程的上下文由业务经快照透传）。
     *
     * @return 恒 true（跳过 async dispatch）
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return true;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        TraceContext.setTraceId(traceId);
        MDC.put(MDC_TRACE_ID_KEY, traceId);
        try {
            response.setHeader(TRACE_ID_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            // 必清双处：容器线程池复用下残留会串号（MDC 串日志、TraceContext 串响应体）
            MDC.remove(MDC_TRACE_ID_KEY);
            TraceContext.clear();
        }
    }

    /**
     * 签发 traceId：优先透传上游 {@code X-Request-Id}（跨服务同源同值），
     * 缺失时本地 fastSimpleUUID 签发（32 位无连字符 UUID，日志友好）。
     *
     * @param request 当前请求
     * @return traceId（永不空白）
     */
    private String resolveTraceId(@NonNull HttpServletRequest request) {
        String upstreamId = StrUtil.trim(request.getHeader(REQUEST_ID_HEADER));
        return StrUtil.isNotBlank(upstreamId) ? upstreamId : IdUtil.fastSimpleUUID();
    }
}
