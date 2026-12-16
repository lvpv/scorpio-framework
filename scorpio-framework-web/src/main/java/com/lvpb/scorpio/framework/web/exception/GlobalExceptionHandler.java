package com.lvpb.scorpio.framework.web.exception;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import com.lvpb.scorpio.framework.web.security.RequestBodyLimitExceededException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器（W-已2 HTTP 纪律 / Q-W07 全类型 / W-已3 数据库脱敏）
 *
 * <p>HTTP 状态映射（同值同义硬验收，禁止 200+body 500 错位态）：</p>
 * <table border="1">
 *   <tr><th>异常</th><th>HTTP</th><th>body</th></tr>
 *   <tr><td>MethodArgumentNotValidException</td><td>400</td><td>DATA_VALIDATION_FAILED + data=字段级错误 Map</td></tr>
 *   <tr><td>HttpMessageNotReadableException</td><td>400</td><td>BODY_NOT_READABLE（cause 链含请求体超限标记时改判 413）</td></tr>
 *   <tr><td>MaxUploadSizeExceededException / Multipart 超限</td><td>413</td><td>REQUEST_BODY_TOO_LARGE</td></tr>
 *   <tr><td>MethodArgumentTypeMismatchException</td><td>400</td><td>PARAM_TYPE_MISMATCH</td></tr>
 *   <tr><td>NoResourceFoundException</td><td>404</td><td>API_NOT_FOUND</td></tr>
 *   <tr><td>BusinessException</td><td><b>200</b></td><td>11 位码 + data（200 方案核心）</td></tr>
 *   <tr><td>FrameworkException</td><td>400/403/404/413</td><td>INVALID_PARAM + reason 文案（禁止兑 INTERNAL_ERROR）</td></tr>
 *   <tr><td>ServerException / Exception 兑底</td><td>500</td><td>INTERNAL_ERROR 固定文案（脱敏）</td></tr>
 * </table>
 *
 * <p><b>数据库异常脱敏（W-已3：12 类名标记 + 26 消息标记嗅探）：</b>5xx 响应
 * 恒为固定文案"系统内部错误"——消息不回显异常原文、{@link ActionResult}
 * 结构本身无 cause 字段（cause 链天然不入响应体），表名/SQL/约束名零泄漏；
 * 完整堆栈仅入 log.error（服务端排障锚点，含 [DB] 分类标记）。</p>
 *
 * <p>traceId 无需处理：core 的 ActionResult 工厂自动从 TraceContext 填充
 * （TraceFilter 先序已签发）。NoResourceFoundException 隶属 ServletException
 * 体系，Spring 按最具体类型优先匹配本类显式声明的 404 处理器，不会落入
 * Exception 兑底。</p>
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
                        error.getDefaultMessage() == null || error.getDefaultMessage().isBlank()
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
        while (cause != null && depth < 8) {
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
     * 200：业务异常（200 方案核心——业务错误 HTTP 200 + body 11 位码 + data）。
     *
     * <p>可预期业务规则失败走此通道；data 字段（结构化错误数据）原样输出。</p>
     * <p><b>协议级业务码例外（2026-10-25 用户裁决补强）</b>：认证/限流/系统错误段的
     * BusinessException 按码段映射 HTTP 状态（401/403/429），其余业务错误一律 200——
     * 同值同义、禁止 HTTP 200 + body 500 错位态。</p>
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
     * 协议级业务码的 HTTP 状态映射（Q-F1-04 冻结规格落地）：
     * BBB=002 认证授权段 → 401（UNAUTHORIZED）/ 403（FORBIDDEN）/ 429（TOO_MANY_REQUESTS）
     * 其余业务码 → 200（200 方案核心——业务错误落 body）。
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
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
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
     * 500：兑底（未识别异常；含数据库异常脱敏——固定文案 + cause 链不入响应体）。
     * <b>MyBatis 包装透传（v1.5 修订）：</b>SQL 改写期（租户拦截器/乐观锁）
     * 抛的 BusinessException 被 PersistenceException → MyBatisSystemException
     * 逐层包装——先沿 cause 链解包（2026-10-31 example-tenant 实测：
     * TENANT_REQUIRED 落 INTERNAL 的错误归类），找到则按业务语义转译；
     * 找不到再走脱敏 500。
     *
     * @param ex 未识别异常
     * @return 业务异常时按码段映射；其余 500 + INTERNAL_ERROR 固定文案（脱敏）
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ActionResult<Object>> handleException(@NonNull Exception ex) {
        BusinessException wrappedBiz = WebExceptionRendering.findBusinessException(ex);
        if (wrappedBiz != null && wrappedBiz != ex) {
            log.warn("[scorpio] 包装透传的业务异常（{} 包装）: code={}, message={}",
                    ex.getClass().getSimpleName(), wrappedBiz.getCode(), wrappedBiz.getMessage());
            return handleBusinessException(wrappedBiz);
        }
        FrameworkException wrappedFw = WebExceptionRendering.findFrameworkException(ex);
        if (wrappedFw != null && wrappedFw != ex) {
            log.warn("[scorpio] 包装透传的机制异常（{} 包装）: module={}, reason={}",
                    ex.getClass().getSimpleName(),
                    wrappedFw.getReason().module(),
                    wrappedFw.getReason().reason());
            return handleFrameworkException(wrappedFw);
        }
        // Sa-Token OAuth / 会话类异常按未登录处理，禁止兑底成「系统内部错误」误导前端
        ResponseEntity<ActionResult<Object>> authish = mapAuthProtocolException(ex);
        if (authish != null) {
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
        while (current != null && depth < 8) {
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
     * 按类名判定 Sa-Token OAuth / NotLogin（web 模块不依赖 sa-token 坐标）。
     */
    @Nullable
    private static ResponseEntity<ActionResult<Object>> mapAuthProtocolException(@NonNull Throwable ex) {
        String name = ex.getClass().getName();
        if (name.startsWith("cn.dev33.satoken.oauth2.exception.")
                || "cn.dev33.satoken.exception.NotLoginException".equals(name)) {
            String msg = ex.getMessage() == null || ex.getMessage().isBlank()
                    ? CoreExceptionCode.UNAUTHORIZED.message()
                    : ex.getMessage();
            log.warn("[scorpio] 认证/OAuth 协议异常: type={}, message={}", name, msg);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ActionResult.error(CoreExceptionCode.UNAUTHORIZED.code(), msg));
        }
        return null;
    }

    /**
     * 业务异常渲染（code + message + data 三要素；message 兜底取异常码默认消息）。
     * v1.5：提取至 {@link WebExceptionRendering}——与 ExceptionTranslationFilter
     * 共享同一套映射纪律（唯一事实源）。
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
     * 数据库异常嗅探（W-已3）：沿 cause 链逐层检查类名（12 标记）与消息
     * （26 标记，忽略大小写）。仅用于日志分类与脱敏裁决，不影响响应体——
     * 5xx 响应恒为固定文案，结构上无泄漏面。
     *
     * @param ex 待嗅探异常（含 cause 链）
     * @return 命中任意标记返回 true
     */
    static boolean isDatabaseRelated(@Nullable Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < CAUSE_CHAIN_MAX_DEPTH) {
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
        if ((message == null || message.isBlank())) {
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
        while (current != null && depth < CAUSE_CHAIN_MAX_DEPTH) {
            if (current instanceof RequestBodyLimitExceededException) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}

