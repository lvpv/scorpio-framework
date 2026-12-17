package com.lvpb.scorpio.framework.web.exception;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.web.security.RequestBodyLimitExceededException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器。业务错误默认 HTTP 200，正文带 11 位码；校验、参数、路径按 400/404；机制异常按原因映射 400/403/404/413。
 *
 * <p>5xx 正文固定为「系统内部错误」，不回显异常原文、表名或 SQL。数据库相关异常只在日志里标 {@code [DB]}。
 * traceId 由 ActionResult 从 TraceContext 填入。未匹配路由走显式 404，不落入兜底 500。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * cause 链嗅探深度上限（环形 cause 防御；真实链条远小于此值）
     */
    private static final int CAUSE_CHAIN_MAX_DEPTH = 16;

    /**
     * 数据库异常类名标记（12 项，contains 匹配类全限定名）
     */
    private static final String[] DB_CLASS_NAME_MARKERS = {
            "BadSqlGrammar",          // SQL 语法错误（Spring 封装）
            "SQLSyntax",              // SQLSyntaxErrorException 等
            "DataIntegrityViolation", // 完整性违例（约束/非空）
            "DuplicateKey",           // 唯一键冲突
            "DataAccess",             // Spring DAO 异常族（含 ResourceFailure/Transient 等）
            "Jdbc",                   // CannotGetJdbcConnection/JdbcIOException 等
            "Connection",             // 连接类异常（连接池/驱动）
            "SQLRecoverable",         // Oracle 可恢复 IO 异常
            "SQLTransient",           // 瞬态异常
            "SQLNonTransient",        // 非瞬态异常
            "SQLTimeout",             // 查询超时
            "SQLException"            // java.sql.SQLException 直投
    };

    /**
     * 数据库异常消息标记（26 项，忽略大小写 contains 匹配）
     */
    private static final String[] DB_MESSAGE_MARKERS = {
            "table", "sql syntax", "syntax error", "duplicate entry", "duplicate key",
            "foreign key", "deadlock", "lock wait", "ora-", "doesn't exist",
            "already exists", "cannot be null", "constraint", "referential integrity",
            "primary key", "unknown column", "unknown table", "invalid column",
            "connection refused", "connection reset", "connection closed",
            "communication link failure", "jdbc", "select ", "insert into", "unique"
    };

    /**
     * 400：数据校验未通过（@Valid/@Validated 失败；字段级错误集合入 data）。
     *
     * @param ex 校验异常
     * @return 400 + DATA_VALIDATION_FAILED + data=Map&lt;field, message&gt;
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ActionResult<Object>> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(error.getField(),
                        !StringUtils.hasText(error.getDefaultMessage())
                                ? CoreExceptionCode.INVALID_PARAM.message()
                                : error.getDefaultMessage()));
        log.warn("[scorpio] 数据校验未通过: {}", fieldErrors);
        BusinessException business = new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, fieldErrors);
        return ResponseEntity.badRequest().body(render(business));
    }

    /**
     * 400/413：请求体不可解析；cause 链含 {@link RequestBodyLimitExceededException}
     * （分块传输绕过 Content-Length 预检、被 LimitedInputStream 封顶）时改判
     * 413 + REQUEST_BODY_TOO_LARGE（web 段码）。
     *
     * @param ex 消息不可读异常
     * @return 400 + BODY_NOT_READABLE，或 413 + REQUEST_BODY_TOO_LARGE
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ActionResult<Object>> handleHttpMessageNotReadable(@NonNull HttpMessageNotReadableException ex) {
        if (isRequestBodyLimitExceeded(ex)) {
            log.warn("[scorpio] 请求体读取超上限（分块绕过被拦截）: {}", ex.getMessage());
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(ActionResult.error(CoreExceptionCode.REQUEST_BODY_TOO_LARGE));
        }
        log.warn("[scorpio] 请求体不可解析: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(ActionResult.error(CoreExceptionCode.BODY_NOT_READABLE));
    }

    /**
     * 413：multipart 单文件/整请求超过 spring.servlet.multipart 上限。
     *
     * @param ex 上传体积超限
     * @return 413 + REQUEST_BODY_TOO_LARGE
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ActionResult<Object>> handleMaxUploadSizeExceeded(
            @NonNull MaxUploadSizeExceededException ex) {
        return uploadTooLarge(ex);
    }

    /**
     * multipart 解析失败：若 cause 为体积超限，改判 413；其余仍 400。
     *
     * @param ex multipart 异常
     * @return 413 或 400
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ActionResult<Object>> handleMultipartException(@NonNull MultipartException ex) {
        if (ex instanceof MaxUploadSizeExceededException max) {
            return uploadTooLarge(max);
        }
        Throwable cause = ex.getCause();
        int depth = 0;
        while (Objects.nonNull(cause) && depth < 8) {
            if (cause instanceof MaxUploadSizeExceededException max) {
                return uploadTooLarge(max);
            }
            String name = cause.getClass().getName();
            if (name.contains("SizeLimitExceededException")
                    || name.contains("FileSizeLimitExceededException")) {
                return uploadTooLarge(ex);
            }
            cause = cause.getCause();
            depth++;
        }
        log.warn("[scorpio] multipart 解析失败: {}", ex.getMessage());
        return ResponseEntity.badRequest()
                .body(ActionResult.error(CoreExceptionCode.INVALID_PARAM.code(), "上传请求解析失败"));
    }

    @NonNull
    private static ResponseEntity<ActionResult<Object>> uploadTooLarge(@NonNull Throwable ex) {
        log.warn("[scorpio] 上传体积超限: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ActionResult.error(
                        CoreExceptionCode.REQUEST_BODY_TOO_LARGE.code(),
                        "上传文件过大（当前上限约 20MB，大文件请用分片上传或缩小文件）"));
    }

    /**
     * 400：参数类型不匹配（@PathVariable/@RequestParam 绑定失败）。
     *
     * @param ex 类型不匹配异常
     * @return 400 + PARAM_TYPE_MISMATCH
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ActionResult<Object>> handleMethodArgumentTypeMismatch(@NonNull MethodArgumentTypeMismatchException ex) {
        log.warn("[scorpio] 参数类型不匹配: name={}, {}", ex.getName(), ex.getMessage());
        return ResponseEntity.badRequest().body(ActionResult.error(CoreExceptionCode.PARAM_TYPE_MISMATCH));
    }

    /**
     * 404：静态资源/未匹配路由（DispatcherServlet 抛出）。
     *
     * @param ex 资源未找到异常
     * @return 404 + API_NOT_FOUND
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ActionResult<Object>> handleNoResourceFound(@NonNull NoResourceFoundException ex) {
        log.warn("[scorpio] 接口不存在: {} {}", ex.getHttpMethod(), ex.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ActionResult.error(CoreExceptionCode.API_NOT_FOUND));
    }

    /**
     * 业务异常。默认可预期失败走 HTTP 200，正文带 11 位码和 data。
     * 未登录、无权限、限流按码映射为 401/403/429。
     *
     * @param ex 业务异常
     * @return HTTP 状态（按码段映射）+ ActionResult（业务码 + data）
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ActionResult<Object>> handleBusinessException(@NonNull BusinessException ex) {
        log.warn("[scorpio] 业务异常: code={}, message={}", ex.getCode(), ex.getMessage());
        return ResponseEntity.status(httpStatusOf(ex))
                .header("Content-Type", "application/json;charset=UTF-8")
                .body(render(ex));
    }

    /**
     * 业务异常的 HTTP 状态，规则见 {@link WebExceptionRendering#httpStatusOf(BusinessException)}。
     *
     * @param ex 业务异常
     * @return HTTP 状态
     */
    private org.springframework.http.HttpStatus httpStatusOf(BusinessException ex) {
        return WebExceptionRendering.httpStatusOf(ex);
    }

    /**
     * 500：服务端异常（非预期系统侧错误）。
     *
     * @param ex 服务端异常
     * @return 500 + INTERNAL_ERROR 固定文案（脱敏）
     */
    @ExceptionHandler(ServerException.class)
    public ResponseEntity<ActionResult<Object>> handleServerException(@NonNull ServerException ex) {
        logServerError("服务端异常", ex);
        return internalError();
    }

    /**
     * 机制失败（无 11 位码）：请求期一律对客透出 reason 文案，禁止兑「系统内部错误」。
     *
     * @param ex 机制异常
     * @return 400/403/404/413 + INVALID_PARAM + reason 文案
     */
    @ExceptionHandler(FrameworkException.class)
    public ResponseEntity<ActionResult<Object>> handleFrameworkException(@NonNull FrameworkException ex) {
        int status = WebExceptionRendering.httpStatusOfFramework(ex);
        String message = !StringUtils.hasText(ex.getMessage())
                ? ex.getReason().message()
                : ex.getMessage();
        if (status >= 500) {
            log.error("[scorpio] 机制异常: module={}, reason={}",
                    ex.getReason().module(), ex.getReason().reason(), ex);
        } else {
            log.warn("[scorpio] 机制异常(对客): module={}, reason={}, message={}",
                    ex.getReason().module(), ex.getReason().reason(), message);
        }
        return ResponseEntity.status(status).body(WebExceptionRendering.renderFramework(ex));
    }

    /**
     * 未识别异常。先沿 cause 链解包业务异常和机制异常；没有再按认证协议或上传超限处理；其余 500，正文固定为内部错误。
     *
     * @param ex 未识别异常
     * @return 业务异常时按码段映射；其余 500 + INTERNAL_ERROR 固定文案（脱敏）
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ActionResult<Object>> handleException(@NonNull Exception ex) {
        BusinessException wrappedBiz = WebExceptionRendering.findBusinessException(ex);
        if (Objects.nonNull(wrappedBiz) && wrappedBiz != ex) {
            log.warn("[scorpio] 包装透传的业务异常（{} 包装）: code={}, message={}",
                    ex.getClass().getSimpleName(), wrappedBiz.getCode(), wrappedBiz.getMessage());
            return handleBusinessException(wrappedBiz);
        }
        FrameworkException wrappedFw = WebExceptionRendering.findFrameworkException(ex);
        if (Objects.nonNull(wrappedFw) && wrappedFw != ex) {
            log.warn("[scorpio] 包装透传的机制异常（{} 包装）: module={}, reason={}",
                    ex.getClass().getSimpleName(),
                    wrappedFw.getReason().module(),
                    wrappedFw.getReason().reason());
            return handleFrameworkException(wrappedFw);
        }
        // Sa-Token OAuth / 会话类异常按未登录处理，禁止兑底成「系统内部错误」误导前端
        ResponseEntity<ActionResult<Object>> authish = mapAuthProtocolException(ex);
        if (Objects.nonNull(authish)) {
            return authish;
        }
        // Tomcat/容器偶发把体积超限包进非 Spring 类型——按类名再嗅探一次
        if (isUploadSizeExceeded(ex)) {
            return uploadTooLarge(ex);
        }
        logServerError("未捕获异常", ex);
        return internalError();
    }

    private static boolean isUploadSizeExceeded(@NonNull Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < 8) {
            if (current instanceof MaxUploadSizeExceededException) {
                return true;
            }
            String name = current.getClass().getName();
            if (name.contains("SizeLimitExceededException")
                    || name.contains("FileSizeLimitExceededException")
                    || name.contains("MaxUploadSizeExceededException")) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    /**
     * 按类名判定 Sa-Token / OAuth（与 Filter 共用 {@link WebExceptionRendering#findSaTokenException}）。
     */
    @Nullable
    private static ResponseEntity<ActionResult<Object>> mapAuthProtocolException(@NonNull Throwable ex) {
        WebExceptionRendering.AuthProtocolMapping mapped = WebExceptionRendering.findSaTokenException(ex);
        if (Objects.isNull(mapped)) {
            return null;
        }
        log.warn("[scorpio] 认证/鉴权协议异常: status={}, code={}, message={}",
                mapped.httpStatus(), mapped.code(), mapped.message());
        return ResponseEntity.status(mapped.httpStatus())
                .body(ActionResult.error(mapped.code(), mapped.message()));
    }

    /**
     * 渲染业务异常，与 Filter 转译共用 {@link WebExceptionRendering}。
     */
    private ActionResult<Object> render(@NonNull BusinessException ex) {
        return WebExceptionRendering.render(ex);
    }

    /**
     * 500 固定渲染：INTERNAL_ERROR 固定文案（5xx 恒不回显异常原文——脱敏结构化保证）。
     */
    private ResponseEntity<ActionResult<Object>> internalError() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ActionResult.error(CoreExceptionCode.INTERNAL_ERROR));
    }

    /**
     * 服务端错误日志：完整堆栈入 log.error；命中数据库嗅探加 [DB] 分类标记。
     */
    private void logServerError(@NonNull String type, @NonNull Throwable ex) {
        if (isDatabaseRelated(ex)) {
            log.error("[scorpio][DB] {}（响应已脱敏，表名/SQL 零泄漏）", type, ex);
            return;
        }
        log.error("[scorpio] {}", type, ex);
    }

    /**
     * 沿 cause 链看类名和消息是否像数据库异常。只用于日志分类，不改变响应体。
     *
     * @param ex 待嗅探异常（含 cause 链）
     * @return 命中任意标记返回 true
     */
    static boolean isDatabaseRelated(@Nullable Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (matchesDbClassName(current) || matchesDbMessage(current)) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    /**
     * 类名标记匹配（全限定名 contains，含包名故 Spring 封装与驱动原生异常均覆盖）。
     */
    private static boolean matchesDbClassName(@NonNull Throwable ex) {
        String className = ex.getClass().getName();
        for (String marker : DB_CLASS_NAME_MARKERS) {
            if (className.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 消息标记匹配（忽略大小写 contains；表名/SQL 片段/连接错误文案命中即视为数据库相关）。
     */
    private static boolean matchesDbMessage(@NonNull Throwable ex) {
        String message = ex.getMessage();
        if (!StringUtils.hasText(message)) {
            return false;
        }
        String lowerCaseMessage = message.toLowerCase();
        for (String marker : DB_MESSAGE_MARKERS) {
            if (lowerCaseMessage.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * cause 链是否含请求体超限标记（RequestBodyLimitFilter 第二防线）。
     */
    private static boolean isRequestBodyLimitExceeded(@NonNull Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (Objects.nonNull(current) && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (current instanceof RequestBodyLimitExceededException) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}

