package com.lvpb.scorpio.framework.web.filter;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.NotLoginTypeCodes;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.web.exception.WebExceptionRendering;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filter 链异常统一转译器（13 号规格 v1.5 修订，2026-10-31 example-tenant 实测回填）
 *
 * <p><b>缺陷背景：</b>GlobalExceptionHandler（@RestControllerAdvice）只覆盖
 * Controller 层——<b>Filter 层抛的业务异常冒到容器成 Tomcat 裸 500 JSON</b>
 * （非 ActionResult 协议）：TenantWebFilter 的 status 防线（TENANT_DISABLED）、
 * auth 的 IP 管控（IP_ACCESS_DENIED）等全部裸奔。本 Filter 在
 * {@code chain.doFilter} 外围兜底，把 Filter 链异常转译为统一 ActionResult。</p>
 *
 * <p><b>order=+11（关键设计）：</b>TraceFilter（+10）之后、一切业务 Filter
 * （auth +12 / tenant +15 / 安全头 +20 / 请求体 +30）之前——洋葱模型下
 * 本 Filter catch 异常时 TraceFilter 尚未执行 finally 清理，traceId 已签发
 * 且仍在 TraceContext 中（ActionResult 工厂自动填充）——异常响应可对日志定位。</p>
 *
 * <p><b>转译纪律（与 GlobalExceptionHandler 同源，见 {@link WebExceptionRendering}）：</b></p>
 * <ul>
 *   <li>BusinessException → 按码段映射（200 方案 + 401/403/429 同值同义）；</li>
 *   <li>ServletException 根因 NotLogin 家族 → 401/403 语义化（2026-11-01 实测补齐：
 *       欢迎页转发链等静态资源 Handler 的拦截异常会被包装成 ServletException 穿透
 *       MVC 层 @RestControllerAdvice（仅覆盖 @RequestMapping 链）——本 Filter 是
 *       这些场景的唯一语义化出口；web 不依赖 sa-token，按类名判定零依赖）；</li>
 *   <li>ServerException / 其余异常 → 500 + INTERNAL_ERROR 固定文案（脱敏）；</li>
 *   <li>响应已 committed（下游已写出部分响应）时不再覆写，仅记日志。</li>
 * </ul>
 *
 * <p>Controller 层异常仍由 GlobalExceptionHandler 处理（本 Filter 只兜
 * doFilter 链上冒出的异常，两者无重叠）。</p>
 *
 * @author lvpb
 */
@Slf4j
@Order(ExceptionTranslationFilter.FILTER_ORDER)
public class ExceptionTranslationFilter extends OncePerRequestFilter {

    /**
     * Filter order：Trace(+10) 之后、一切业务 Filter（auth +12/tenant +15/
     * 安全头 +20/请求体 +30）之前——洋葱模型下 catch 时 traceId 已签发未清理
     */
    public static final int FILTER_ORDER = org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 11;

    /**
     * sa-token 未登录异常类名（web 不依赖 sa-token——按类名判定零依赖）
     */
    private static final String NOT_LOGIN_EXCEPTION = "cn.dev33.satoken.exception.NotLoginException";

    /**
     * sa-token 账号封禁异常类名（401 同族——封禁即拒绝当前会话）
     */
    private static final String DISABLE_EXCEPTION = "cn.dev33.satoken.exception.DisableServiceException";

    /**
     * sa-token 权限不足异常类名（403）
     */
    private static final String NOT_PERMISSION_EXCEPTION = "cn.dev33.satoken.exception.NotPermissionException";

    /**
     * sa-token 角色不匹配异常类名（403）
     */
    private static final String NOT_ROLE_EXCEPTION = "cn.dev33.satoken.exception.NotRoleException";

    /**
     * 拦截转译：Filter 链异常 → 统一 ActionResult 响应。
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response, @NonNull FilterChain chain)
            throws ServletException, IOException {        try {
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
            Throwable root = ex;
            while (ObjectUtil.isNotNull(root.getCause()) && root.getCause() != root) {
                root = root.getCause();
            }
            String rootName = root.getClass().getName();
            if (NOT_LOGIN_EXCEPTION.equals(rootName)) {
                String scene = readNotLoginType(root);
                ExceptionCode code = NotLoginTypeCodes.codeOf(scene);
                log.warn("[scorpio] Filter 层未登录: scene={}, message={}", scene, root.getMessage());
                writeActionResult(response, HttpServletResponse.SC_UNAUTHORIZED,
                        ActionResult.error(code.code(), NotLoginTypeCodes.messageOf(scene)));
                return;
            }
            if (DISABLE_EXCEPTION.equals(rootName)
                    || NOT_PERMISSION_EXCEPTION.equals(rootName)
                    || NOT_ROLE_EXCEPTION.equals(rootName)) {
                boolean unauthorized = DISABLE_EXCEPTION.equals(rootName);
                log.warn("[scorpio] Filter 层拦截异常: type={}, message={}", rootName, root.getMessage());
                writeActionResult(response,
                        unauthorized ? HttpServletResponse.SC_UNAUTHORIZED : HttpServletResponse.SC_FORBIDDEN,
                        ActionResult.error(unauthorized
                                ? CoreExceptionCode.UNAUTHORIZED
                                : CoreExceptionCode.FORBIDDEN));
                return;
            }
            log.error("[scorpio] Filter 层未捕获异常（响应已脱敏）", ex);
            writeActionResult(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    ActionResult.error(com.lvpb.scorpio.framework.core.exception.CoreExceptionCode.INTERNAL_ERROR));
        } catch (Exception ex) {
            String name = ex.getClass().getName();
            if (name.startsWith("cn.dev33.satoken.oauth2.exception.")
                    || NOT_LOGIN_EXCEPTION.equals(name)) {
                String msg = ObjectUtil.defaultIfNull(ex.getMessage(), CoreExceptionCode.UNAUTHORIZED.message());
                log.warn("[scorpio] Filter 层认证/OAuth 异常: type={}, message={}", name, msg);
                writeActionResult(response, HttpServletResponse.SC_UNAUTHORIZED,
                        ActionResult.error(CoreExceptionCode.UNAUTHORIZED.code(), msg));
                return;
            }
            log.error("[scorpio] Filter 层未捕获异常（响应已脱敏）", ex);
            writeActionResult(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    ActionResult.error(com.lvpb.scorpio.framework.core.exception.CoreExceptionCode.INTERNAL_ERROR));
        }
    }

    /**
     * 反射读 {@code NotLoginException#getType()}（web 不依赖 sa-token 类）。
     */
    @Nullable
    private static String readNotLoginType(Throwable notLogin) {
        try {
            Object type = notLogin.getClass().getMethod("getType").invoke(notLogin);
            return ObjectUtil.isNull(type) ? null : String.valueOf(type);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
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
        if (StrUtil.isNotBlank(body)) {
            response.getWriter().write(body);
        }
    }
}
