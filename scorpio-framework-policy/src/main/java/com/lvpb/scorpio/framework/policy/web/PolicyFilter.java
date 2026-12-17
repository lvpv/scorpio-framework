package com.lvpb.scorpio.framework.policy.web;

import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import com.lvpb.scorpio.framework.policy.resolve.PolicyResolver;
import com.lvpb.scorpio.framework.policy.snapshot.PolicySnapshot;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

/**
 * 策略解析 Filter（请求最外层一次解析、五模块共读）
 *
 * <p>去掉 contextPath 后各消费方使用同一路径，结果写入
 * {@code ResolvedPolicy.normalizedUri}。然后只读快照并合并，写入
 * {@link RequestPolicyContext}。请求结束时必须清空，避免线程池复用串策略。</p>
 *
 * <p><b>装配纪律</b>：</p>
 * <ul>
 * <li>顺序 {@link #FILTER_ORDER} = {@link Ordered#HIGHEST_PRECEDENCE} + 40——
 * web 四 Filter（10/11/20/30）之后、protection body 缓存（+100）与
 * auth（11）/tenant（15）之前：消费方进场景时策略上下文已就位</li>
 * <li>解析降级 fail-open：解析异常 ERROR 记日志后<b>不填充上下文</b>（消费方
 * 判 null 走自有原语义）——policy 是增强非前置，不因自身故障拦流量；
 * 默认 AUTH=ENABLE 保安全向</li>
 * <li>异步 dispatch 跳过（首次请求线程 finally 已收尾——同 TraceContextFilter）</li>
 *
 * </ul>
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@Order(PolicyFilter.FILTER_ORDER)
public class PolicyFilter extends OncePerRequestFilter {

    /**
     * Filter 顺序（web 之后、protection/auth/tenant 之前——见类注释装配纪律）
     */
    public static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 40;

    private final PolicyResolver resolver;
    private final PolicySnapshot snapshot;

    /**
     * 构造注入。
     *
     * @param resolver 解析器
     * @param snapshot 快照（只读——热路径不查 Store）
     */
    public PolicyFilter(@NonNull PolicyResolver resolver, @NonNull PolicySnapshot snapshot) {
        this.resolver = resolver;
        this.snapshot = snapshot;
    }

    /**
     * 异步 dispatch 跳过：ASYNC 完成后的二次进入不重复解析（首次请求线程 finally
     * 已收尾一次；异步结果线程不经策略上下文透传）。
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
        String normalizedUri = normalizeUri(request);
        try {
            ResolvedPolicy resolved = resolver.resolve(normalizedUri, request.getMethod().toUpperCase(),
                    snapshot.current());
            RequestPolicyContext.setPolicy(resolved);
        } catch (Exception e) {
            // fail-open 降级：不填充上下文，消费方判 null 走原语义（默认 AUTH=ENABLE 保安全向）
            log.error("[scorpio][policy] 策略解析失败本次请求降级原语义（uri: {} | method: {}）: {}",
                    normalizedUri, request.getMethod(), e.getMessage(), e);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            RequestPolicyContext.clear();
        }
    }

    /**
     * contextPath 归一化（requestURI 剥 contextPath，一次归一化消费方零分叉）。
     *
     * <p>requestURI 恰为 contextPath（应用根请求 {@code /app}）时剥离后为空——
     * 回落 {@code /}（根路径语义，自评审 P2 修正：不得原样返回未剥离值）。</p>
     *
     * @param request 当前请求
     * @return 归一化 URI（contextPath 为空时原样返回——ROOT 部署）
     */
    private String normalizeUri(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if ((StringUtils.hasText(contextPath)) && requestUri.startsWith(contextPath)) {
            String stripped = requestUri.substring(contextPath.length());
            return (Objects.isNull(stripped) || stripped.isEmpty()) ? "/" : stripped;
        }
        return requestUri;
    }
}