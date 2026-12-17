package com.lvpb.scorpio.framework.core.exception;

import java.io.Serial;

/**
 * 系统侧错误。web 映射 5xx，响应正文脱敏。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class ServerException extends BaseException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * @param code 异常码；消息用码的默认文案
     */
    public ServerException(ExceptionCode code) {
        super(code);
    }

    /**
     * @param code    异常码
     * @param message 对客文案；响应仍脱敏为固定内部错误
     */
    public ServerException(ExceptionCode code, String message) {
        super(code, message);
    }

    /**
     * @param code  异常码
     * @param cause 原因
     */
    public ServerException(ExceptionCode code, Throwable cause) {
        super(code, code.message(), cause);
    }

    /**
     * @param code    异常码
     * @param message 日志文案
     * @param cause   原因
     */
    public ServerException(ExceptionCode code, String message, Throwable cause) {
        super(code, message, cause);
    }

    /**
     * 使用内部错误码。
     *
     * @param message 日志文案
     */
    public ServerException(String message) {
        super(CoreExceptionCode.INTERNAL_ERROR, message);
    }
}
