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

/**
 * 业务/机制异常 → HTTP 响应的共享渲染工具（13 号规格 v1.5 修订，2026-10-31；
 * FrameworkException 对客通道 2026-12-12 回填）。
 *
 * <p><b>抽取动因（example-tenant 实测双缺陷回填）：</b></p>
 * <ul>
 *   <li><b>Filter 层异常断供</b>——TenantWebFilter 抛 BusinessException
 *       （TENANT_DISABLED 等）时无人转译，冒到容器层成 Tomcat 裸 500——
 *       web 模块新增 {@code ExceptionTranslationFilter}（Filter 链异常统一
 *       转译），需与 GlobalExceptionHandler 共享同一套映射纪律
 *       （200 方案 + 协议级码段 401/403/429 同值同义）——本类即唯一事实源；</li>
 *   <li><b>MyBatis 包装透传</b>——SQL 改写期（TenantLineInnerInterceptor）
 *       抛的业务异常被 MyBatisSystemException 包装，兜底处理器需沿 cause 链
 *       解包（{@link #findBusinessException}）；</li>
 *   <li><b>机制异常误兑底</b>——file 校验（类型不符/超限/越权）等抛
 *       {@link FrameworkException} 时若一律兑成「系统内部错误」，前端无法纠错
 *       （file-lab 实测两轮）。请求期机制失败一律对客透出 reason 文案，
 *       禁止再兑底成 {@link CoreExceptionCode#INTERNAL_ERROR}。</li>
 * </ul>
 *
 * <p>traceId 依赖 core 的 ActionResult 工厂自动填充（Filter 场景由
 * ExceptionTranslationFilter 的 order 保证 TraceFilter 已先序签发且未清理）。</p>
 *
 * @author lvpb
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
        if (ex == null) {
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
            String msg = ex.getMessage() == null || ex.getMessage().isBlank()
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
        while (current != null && depth < CAUSE_CHAIN_MAX_DEPTH) {
            AuthProtocolMapping mapped = mapSaTokenException(current);
            if (mapped != null) {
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
            return type == null ? null : String.valueOf(type);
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
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? ex.getReason().message()
                : ex.getMessage();
        return ActionResult.error(CoreExceptionCode.INVALID_PARAM.code(), message);
    }

    /**
     * 协议级业务码的 HTTP 状态映射（Q-F1-04 冻结规格落地 + 25 号批 1 评审扩展）：
     *
     * <p><b>优先通道</b>：码自带 {@code ExceptionCode.httpStatus()}（core 契约扩展——
     * protection 等防护域码表五档携带 401/400/409/429/503，REST 语义对外可见）。</p>
     *
     * <p><b>回落通道</b>（无携带——现有行为不变）：UNAUTHORIZED → 401 /
     * FORBIDDEN → 403 / TOO_MANY_REQUESTS → 429；其余业务码 → 200（200 方案核心
     * ——业务错误落 body，禁止 200+500 错位态）。</p>
     *
     * @param ex 业务异常（非 null）
     * @return HTTP 状态
     */
    public static HttpStatus httpStatusOf(@NonNull BusinessException ex) {
        // 优先：码自带 HTTP 语义（ExceptionCode 契约扩展——default 200 不破坏现有码表）
        if (ex.getExceptionCode() != null && ex.getExceptionCode().httpStatus() != 200) {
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
        while (current != null && depth < CAUSE_CHAIN_MAX_DEPTH) {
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
        while (current != null && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (current instanceof FrameworkException framework) {
                return framework;
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }
}
