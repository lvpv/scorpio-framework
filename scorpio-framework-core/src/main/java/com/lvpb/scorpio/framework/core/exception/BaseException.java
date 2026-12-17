package com.lvpb.scorpio.framework.core.exception;

import java.io.Serial;
import java.io.Serializable;
import lombok.Getter;

/**
 * 带 {@link ExceptionCode} 的异常基类（协议/业务与系统错误共用）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public abstract class BaseException extends RuntimeException implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 异常码（11 位协议码） */
    private final ExceptionCode exceptionCode;

    /** 对外/日志可读消息 */
    private final String message;

    protected BaseException(ExceptionCode exceptionCode) {
        this(exceptionCode, exceptionCode.message());
    }

    protected BaseException(ExceptionCode exceptionCode, String message) {
        super(message);
        this.exceptionCode = exceptionCode;
        this.message = message;
    }

    protected BaseException(ExceptionCode exceptionCode, String message, Throwable cause) {
        super(message, cause);
        this.exceptionCode = exceptionCode;
        this.message = message;
    }

    /**
     * @return 11 位异常码
     */
    public long getCode() {
        return exceptionCode.code();
    }

    /**
     * @return 对外消息
     */
    @Override
    public String getMessage() {
        return message;
    }
}
