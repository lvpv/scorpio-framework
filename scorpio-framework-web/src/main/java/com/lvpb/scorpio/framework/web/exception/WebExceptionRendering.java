package com.lvpb.scorpio.framework.web.exception;

import java.util.Objects;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.NotLoginTypeCodes;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

/**
 * 把业务异常和机制异常渲染成 HTTP 状态与 {@link ActionResult}。
 * {@link GlobalExceptionHandler} 与 {@link com.lvpb.scorpio.framework.web.filter.ExceptionTranslationFilter} 共用。
 *
 * <p>业务码默认 HTTP 200，正文带 11 位码；码自带 {@code httpStatus()}，或为未登录、无权限、限流时，改用对应状态。
 * {@link FrameworkException} 对客输出原因文案，不换成「系统内部错误」。
 * 沿 cause 链解包被持久层包装的业务异常和机制异常。traceId 由 ActionResult 从 TraceContext 填入。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class WebExceptionRendering {

    /**
     * cause 链嗅探深度上限（环形 cause 防御）
     */
    private static final int CAUSE_CHAIN_MAX_DEPTH = 16;

    private static final String NOT_LOGIN_EXCEPTION = "cn.dev33.satoken.exception.NotLoginException";
    private static final String DISABLE_EXCEPTION = "cn.dev33.satoken.exception.DisableServiceException";
    private static final String NOT_PERMISSION_EXCEPTION = "cn.dev33.satoken.exception.NotPermissionException";
    private static final String NOT_ROLE_EXCEPTION = "cn.dev33.satoken.exception.NotRoleException";

    private WebExceptionRendering() {
    }

    /**
     * Sa-Token / OAuth2 协议异常映射结果（web 不依赖 sa-token 坐标，按类名判定）。
     *
     * @param httpStatus HTTP 状态
     * @param code       协议码
     * @param message    对客文案
     */
    public record AuthProtocolMapping(int httpStatus, long code, @NonNull String message) {
    }

    /**
     * 映射 Sa-Token 未登录 / 封禁 / 权限 / 角色，以及 oauth2.exception.*。
     * Advice 与 Filter 共用——唯一事实源。
     *
     * @param ex 顶层或根因异常
     * @return 映射；非本族返回 null
     */
    public static @Nullable AuthProtocolMapping mapSaTokenException(@Nullable Throwable ex) {
        if (Objects.isNull(ex)) {
            return null;
        }
        return mapSaTokenByClassName(ex.getClass().getName(), ex);
    }

    /**
     * 按类名映射（契约测可传入伪装类名；生产只经 {@link #mapSaTokenException}）。
     */
    static @Nullable AuthProtocolMapping mapSaTokenByClassName(@NonNull String name, @NonNull Throwable ex) {
        if (NOT_LOGIN_EXCEPTION.equals(name)) {
            String scene = readNotLoginType(ex);
            ExceptionCode code = NotLoginTypeCodes.codeOf(scene);
            return new AuthProtocolMapping(HttpStatus.UNAUTHORIZED.value(), code.code(),
                    NotLoginTypeCodes.messageOf(scene));
        }
        if (DISABLE_EXCEPTION.equals(name)) {
            return new AuthProtocolMapping(HttpStatus.UNAUTHORIZED.value(),
                    CoreExceptionCode.UNAUTHORIZED.code(), CoreExceptionCode.UNAUTHORIZED.message());
        }
        if (NOT_PERMISSION_EXCEPTION.equals(name) || NOT_ROLE_EXCEPTION.equals(name)) {
            return new AuthProtocolMapping(HttpStatus.FORBIDDEN.value(),
                    CoreExceptionCode.FORBIDDEN.code(), CoreExceptionCode.FORBIDDEN.message());
        }
        if (name.startsWith("cn.dev33.satoken.oauth2.exception.")) {
            String msg = !StringUtils.hasText(ex.getMessage())
                    ? CoreExceptionCode.UNAUTHORIZED.message()
                    : ex.getMessage();
            return new AuthProtocolMapping(HttpStatus.UNAUTHORIZED.value(),
                    CoreExceptionCode.UNAUTHORIZED.code(), msg);
        }
        return null;
    }

    /**
     * 沿 cause 链找首个可映射的 Sa-Token / OAuth2 异常。
     */
    public static @Nullable AuthProtocolMapping findSaTokenException(@Nullable Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < CAUSE_CHAIN_MAX_DEPTH) {
            AuthProtocolMapping mapped = mapSaTokenException(current);
            if (Objects.nonNull(mapped)) {
                return mapped;
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }

    private static @Nullable String readNotLoginType(Throwable notLogin) {
        try {
            Object type = notLogin.getClass().getMethod("getType").invoke(notLogin);
            return Objects.isNull(type) ? null : String.valueOf(type);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    /**
     * 业务异常渲染（code + message + data 三要素；message 兜底取异常码默认消息）。
     *
     * @param ex 业务异常（非 null）
     * @return ActionResult
     */
    public static ActionResult<Object> render(@NonNull BusinessException ex) {
        String message = Objects.requireNonNullElse(ex.getMessage(), ex.getExceptionCode().message());
        return ActionResult.build(ex.getCode(), message, ex.getData());
    }

    /**
     * 机制异常对客渲染：body 使用 INVALID_PARAM + reason 文案（永不兑成「系统内部错误」）。
     *
     * @param ex 机制异常（非 null）
     * @return ActionResult
     */
    public static ActionResult<Object> renderFramework(@NonNull FrameworkException ex) {
        String message = !StringUtils.hasText(ex.getMessage())
                ? ex.getReason().message()
                : ex.getMessage();
        return ActionResult.error(CoreExceptionCode.INVALID_PARAM.code(), message);
    }

    /**
     * 业务异常的 HTTP 状态。
     *
     * <p>码自带 {@code ExceptionCode.httpStatus()} 且不是 200 时用该值。
     * 否则未登录 401、无权限 403、限流 429，其余业务码 200，错误在正文。</p>
     *
     * @param ex 业务异常（非 null）
     * @return HTTP 状态
     */
    public static HttpStatus httpStatusOf(@NonNull BusinessException ex) {
        // 码自带非 200 状态时优先使用
        if (Objects.nonNull(ex.getExceptionCode()) && ex.getExceptionCode().httpStatus() != 200) {
            return HttpStatus.valueOf(ex.getExceptionCode().httpStatus());
        }
        long code = ex.getCode();
        if (code == CoreExceptionCode.UNAUTHORIZED.code()) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (code == CoreExceptionCode.FORBIDDEN.code()) {
            return HttpStatus.FORBIDDEN;
        }
        if (code == CoreExceptionCode.TOO_MANY_REQUESTS.code()) {
            return HttpStatus.TOO_MANY_REQUESTS;
        }
        return HttpStatus.OK;
    }

    /**
     * 机制异常 HTTP 状态（与 {@link #renderFramework} 配套——禁止再兑 500「系统内部错误」）。
     *
     * <p>file 域细分：越权 403 / 不存在 404 / 超限 413；其余机制失败统一 400。</p>
     *
     * @param ex 机制异常（非 null）
     * @return HTTP 状态码（Servlet 语义整数）
     */
    public static int httpStatusOfFramework(@NonNull FrameworkException ex) {
        String module = ex.getReason().module();
        String reason = ex.getReason().reason();
        if ("file".equals(module)) {
            return switch (reason) {
                case "FILE_ACCESS_DENIED" -> HttpStatus.FORBIDDEN.value();
                case "FILE_NOT_FOUND" -> HttpStatus.NOT_FOUND.value();
                case "FILE_TOO_LARGE", "FILE_QUOTA_EXCEEDED" -> HttpStatus.PAYLOAD_TOO_LARGE.value();
                default -> HttpStatus.BAD_REQUEST.value();
            };
        }
        if ("plugin".equals(module) && "PLUGIN_FEATURE_DISABLED".equals(reason)) {
            return HttpStatus.FORBIDDEN.value();
        }
        if ("open".equals(module)) {
            return switch (reason) {
                case "OPEN_IDEMPOTENCY_CONFLICT", "OPEN_IDEMPOTENCY_PAYLOAD_MISMATCH" ->
                        HttpStatus.CONFLICT.value();
                default -> HttpStatus.BAD_REQUEST.value();
            };
        }
        return HttpStatus.BAD_REQUEST.value();
    }

    /**
     * 沿 cause 链解包业务异常（MyBatis/Spring DAO 体系包装透传通道）：
     * SQL 改写期（租户拦截器/乐观锁等）抛的 BusinessException 会被
     * PersistenceException → MyBatisSystemException 逐层包装——本方法
     * 递归找首个 BusinessException 供兜底处理器按业务语义转译。
     *
     * @param ex 顶层异常（可 null）
     * @return cause 链上的业务异常；无则 null
     */
    public static @Nullable BusinessException findBusinessException(@Nullable Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (current instanceof BusinessException business) {
                return business;
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }

    /**
     * 沿 cause 链解包机制异常（Filter/包装透传与 {@link #findBusinessException} 对称）。
     *
     * @param ex 顶层异常（可 null）
     * @return cause 链上的机制异常；无则 null
     */
    public static @Nullable FrameworkException findFrameworkException(@Nullable Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (current instanceof FrameworkException framework) {
                return framework;
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }
}
