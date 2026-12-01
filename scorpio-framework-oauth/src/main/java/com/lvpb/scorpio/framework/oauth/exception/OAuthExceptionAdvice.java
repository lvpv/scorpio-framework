package com.lvpb.scorpio.framework.oauth.exception;

import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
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
 * OAuth2 协议异常转译器（R15：对外仅 CoreExceptionCode；细分码透传 data.oauthCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@RestControllerAdvice
public class OAuthExceptionAdvice {

    /**
     * SaOAuth2Exception → 400 + core 协议码 + data.oauthCode。
     *
     * @param ex OAuth2 组件异常
     * @return 协议级响应
     */
    @ExceptionHandler(SaOAuth2Exception.class)
    public ResponseEntity<ActionResult<Object>> handleOAuthException(@NonNull SaOAuth2Exception ex) {
        int oauthCode = ex.getCode();
        CoreExceptionCode scorpio = translate(oauthCode);
        log.warn("[scorpio] oauth 协议异常: oauthCode={}, {} → scorpio={}",
                oauthCode, ex.getMessage(), scorpio.code());
        Map<String, Object> data = new HashMap<>(4);
        data.put("oauthCode", oauthCode);
        data.put("reason", scorpio.name());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ActionResult.build(scorpio.code(), ex.getMessage(), data));
    }

    /**
     * 官方细分码 → core 共享协议码。
     *
     * @param oauthCode 组件细分码
     * @return core 协议码
     */
    private CoreExceptionCode translate(int oauthCode) {
        return switch (oauthCode) {
            case 30105, 30122, 30115 -> CoreExceptionCode.CLIENT_UNAUTHORIZED;
            case 30106, 30107, 30110, 30111 -> CoreExceptionCode.TOKEN_INVALID;
            case 30108, 30109, 30112, 30102 -> CoreExceptionCode.FORBIDDEN;
            case 30103, 30113, 30114, 30120 -> CoreExceptionCode.INVALID_PARAM;
            case 30125, 30126, 30131, 30132, 30133, 30134, 30141, 30142 ->
                    CoreExceptionCode.INVALID_PARAM;
            case 30161 -> CoreExceptionCode.UNAUTHORIZED;
            case 30101, 30104, 30127, 30151 -> CoreExceptionCode.INVALID_PARAM;
            default -> CoreExceptionCode.BUSINESS_ERROR;
        };
    }
}
