package com.lvpb.scorpio.framework.web.filter;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.web.exception.WebExceptionRendering;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 把 Filter 链上的异常写成统一 {@link ActionResult}。Controller 异常仍由 {@link com.lvpb.scorpio.framework.web.exception.GlobalExceptionHandler} 处理。
 *
 * <p>顺序在 TraceFilter 之后、业务 Filter 之前，捕获时 traceId 已写入且尚未清理。
 * 映射与全局异常处理相同，见 {@link WebExceptionRendering}：业务异常按码映射；
 * Sa-Token 未登录或无权限按类名识别为 401/403（本模块不依赖 sa-token）；
 * 其余为 500，正文固定为内部错误。响应已提交时只记日志。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@Order(ExceptionTranslationFilter.FILTER_ORDER)
public class ExceptionTranslationFilter extends OncePerRequestFilter {

    /**
     * 顺序：TraceFilter 之后、业务 Filter 之前，捕获时 traceId 仍在。
     */
    public static final int FILTER_ORDER = org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 11;

    /**
     * 拦截转译：Filter 链异常 → 统一 ActionResult 响应。
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response, @NonNull FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (BusinessException ex) {
            log.warn("[scorpio] Filter 层业务异常: code={}, message={}", ex.getCode(), ex.getMessage());
            writeActionResult(response, WebExceptionRendering.httpStatusOf(ex).value(),
                    WebExceptionRendering.render(ex));
        } catch (ServerException ex) {
            log.error("[scorpio] Filter 层服务端异常（响应已脱敏）", ex);
            writeActionResult(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    ActionResult.error(CoreExceptionCode.INTERNAL_ERROR));
        } catch (FrameworkException ex) {
            ActionResult<Object> body = WebExceptionRendering.renderFramework(ex);
            int status = WebExceptionRendering.httpStatusOfFramework(ex);
            if (status >= 500) {
                log.error("[scorpio] Filter 层机制异常: module={}, reason={}",
                        ex.getReason().module(), ex.getReason().reason(), ex);
            } else {
                log.warn("[scorpio] Filter 层机制异常(对客): module={}, reason={}, message={}",
                        ex.getReason().module(), ex.getReason().reason(), ex.getMessage());
            }
            writeActionResult(response, status, body);
        } catch (ServletException ex) {
            if (writeSaTokenIfPresent(response, ex)) {
                return;
            }
            log.error("[scorpio] Filter 层未捕获异常（响应已脱敏）", ex);
            writeActionResult(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    ActionResult.error(CoreExceptionCode.INTERNAL_ERROR));
        } catch (Exception ex) {
            if (writeSaTokenIfPresent(response, ex)) {
                return;
            }
            log.error("[scorpio] Filter 层未捕获异常（响应已脱敏）", ex);
            writeActionResult(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    ActionResult.error(CoreExceptionCode.INTERNAL_ERROR));
        }
    }

    private boolean writeSaTokenIfPresent(@NonNull HttpServletResponse response, @NonNull Throwable ex)
            throws IOException {
        WebExceptionRendering.AuthProtocolMapping mapped = WebExceptionRendering.findSaTokenException(ex);
        if (Objects.isNull(mapped)) {
            return false;
        }
        log.warn("[scorpio] Filter 层认证/鉴权异常: status={}, code={}, message={}",
                mapped.httpStatus(), mapped.code(), mapped.message());
        writeActionResult(response, mapped.httpStatus(),
                ActionResult.error(mapped.code(), mapped.message()));
        return true;
    }

    /**
     * 写出统一响应体（JSON + UTF-8）；已 committed 时跳过（下游已部分写出）。
     */
    private void writeActionResult(@NonNull HttpServletResponse response, int status,
            @NonNull ActionResult<Object> result) throws IOException {
        if (response.isCommitted()) {
            log.warn("[scorpio] 响应已提交，Filter 异常无法转译（status={} body 已部分写出）", status);
            return;
        }
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        String body = com.lvpb.scorpio.framework.core.util.JsonUtils.toJson(result);
        if (StringUtils.hasText(body)) {
            response.getWriter().write(body);
        }
    }
}
