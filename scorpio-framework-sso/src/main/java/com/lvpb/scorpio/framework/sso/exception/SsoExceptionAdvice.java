package com.lvpb.scorpio.framework.sso.exception;

import cn.dev33.satoken.sso.exception.SaSsoException;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * SSO 协议异常转译器（R15：对外仅 CoreExceptionCode；细分码透传 data.ssoCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@RestControllerAdvice
public class SsoExceptionAdvice {

    /**
     * SaSsoException → 400 + core 协议码 + data.ssoCode。
     *
     * @param ex SSO 组件异常
     * @return 协议级响应
     */
    @ExceptionHandler(SaSsoException.class)
    public ResponseEntity<ActionResult<Object>> handleSsoException(@NonNull SaSsoException ex) {
        CoreExceptionCode mapped = translate(ex.getCode());
        log.warn("[scorpio] SSO 协议异常: ssoCode={}, {} → scorpio={}",
                ex.getCode(), ex.getMessage(), mapped.code());
        Map<String, Object> data = new HashMap<>(4);
        data.put("ssoCode", ex.getCode());
        data.put("reason", mapped.name());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ActionResult.build(mapped.code(), ex.getMessage(), data));
    }

    /**
     * 官方细分码 → core 共享协议码。
     *
     * @param ssoCode 组件细分码
     * @return core 协议码
     */
    @NonNull
    private CoreExceptionCode translate(int ssoCode) {
        return switch (ssoCode) {
            case 30001, 30002, 30014, 30015 -> CoreExceptionCode.INVALID_PARAM;
            case 30003, 30008, 30009 -> CoreExceptionCode.CLIENT_UNAUTHORIZED;
            case 30004, 30005, 30011 -> CoreExceptionCode.TOKEN_INVALID;
            case 30006 -> CoreExceptionCode.FORBIDDEN;
            case 30007 -> CoreExceptionCode.INVALID_PARAM;
            case 30010, 30012 -> CoreExceptionCode.MIDDLEWARE_UNAVAILABLE;
            case 30013 -> CoreExceptionCode.CLIENT_UNAUTHORIZED;
            case 30021, 30022, 30023, 30024 -> CoreExceptionCode.BUSINESS_ERROR;
            default -> CoreExceptionCode.BUSINESS_ERROR;
        };
    }
}
