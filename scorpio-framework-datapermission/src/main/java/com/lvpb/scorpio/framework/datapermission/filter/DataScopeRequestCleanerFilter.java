package com.lvpb.scorpio.framework.datapermission.filter;

import com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 数据权限请求出口清理 Filter（清单）。
 *
 * <p><b>问题</b>：请求级缓存 ThreadLocal（同请求多表共享一次范围集）的
 * clearAll 此前只有 @IgnoreDataScope AOP 与编程式模板两个清理点——普通
 * 请求写入缓存后线程池复用，同 userId 的下一请求命中缓存判断即复用
 * stale 范围（管理员调整用户数据权限后同线程后续请求仍按旧范围执行）。</p>
 *
 * <p><b>修复</b>：请求出口无条件清理（Finally 兜底——Filter 最外层先入后出，
 * 覆盖一切请求路径含异常）；AOP/编程式清理点保留（非请求线程场景仍需）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class DataScopeRequestCleanerFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 请求出口无条件清理（ThreadLocal 防线程池复用泄漏——stale 范围防线）
            DataScopeIgnoreContext.clearAll();
        }
    }
}
