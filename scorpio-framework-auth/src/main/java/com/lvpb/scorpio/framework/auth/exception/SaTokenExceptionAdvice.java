package com.lvpb.scorpio.framework.auth.exception;

import cn.dev33.satoken.apikey.exception.ApiKeyException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Sa-Token 鉴权异常 → {@link ExceptionCode} + {@link ActionResult}。
 *
 * <p>未登录场景对齐
 * <a href="https://sa-token.com/fun/not-login-scene.html">NotLoginException 场景值</a>。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SaTokenExceptionAdvice {

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ActionResult<Void>> handleNotLogin(@NonNull NotLoginException ex) {
        ExceptionCode code = NotLoginScenes.codeOf(ex.getType());
        String message = NotLoginScenes.messageOf(ex.getType());
        log.warn("[scorpio][auth] 未登录: type={}, code={}", ex.getType(), code.code());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ActionResult.error(code.code(), message));
    }

    @ExceptionHandler(ApiKeyException.class)
    public ResponseEntity<ActionResult<Void>> handleApiKey(@NonNull ApiKeyException ex) {
        log.warn("[scorpio][auth] ApiKey 无效: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ActionResult.error(
                        CoreExceptionCode.TOKEN_INVALID.code(),
                        ex.getMessage() == null || ex.getMessage().isBlank()
                                ? CoreExceptionCode.TOKEN_INVALID.message()
                                : ex.getMessage()));
    }

    @ExceptionHandler(NotPermissionException.class)
    public ResponseEntity<ActionResult<Void>> handleNotPermission(@NonNull NotPermissionException ex) {
        log.warn("[scorpio][auth] 无权限: code={}", ex.getPermission());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ActionResult.error(CoreExceptionCode.FORBIDDEN));
    }

    @ExceptionHandler(NotRoleException.class)
    public ResponseEntity<ActionResult<Void>> handleNotRole(@NonNull NotRoleException ex) {
        log.warn("[scorpio][auth] 无角色: role={}", ex.getRole());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ActionResult.error(CoreExceptionCode.FORBIDDEN));
    }
}
