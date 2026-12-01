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

    public ServerException(ExceptionCode code) {
        super(code);
    }

    public ServerException(ExceptionCode code, String message) {
        super(code, message);
    }

    public ServerException(ExceptionCode code, Throwable cause) {
        super(code, code.message(), cause);
    }

    public ServerException(ExceptionCode code, String message, Throwable cause) {
        super(code, message, cause);
    }

    public ServerException(String message) {
        super(CoreExceptionCode.INTERNAL_ERROR, message);
    }
}
