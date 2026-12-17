package com.lvpb.scorpio.framework.core.exception;

import java.io.Serial;
import lombok.Getter;

/**
 * 业务/协议异常。调用方可见；web 多数映射 HTTP 200 + 11 位码。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public class BusinessException extends BaseException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 可选附加数据（如校验字段错误列表）；无则 null */
    private final Object data;

    /**
     * @param code 异常码；消息用码的默认文案，data 为 null
     */
    public BusinessException(ExceptionCode code) {
        super(code);
        this.data = null;
    }

    /**
     * @param code 异常码
     * @param data 附加数据，可为 null
     */
    public BusinessException(ExceptionCode code, Object data) {
        super(code);
        this.data = data;
    }

    /**
     * 使用通用业务失败码。
     *
     * @param message 对客文案
     */
    public BusinessException(String message) {
        super(CoreExceptionCode.BUSINESS_ERROR, message);
        this.data = null;
    }

    /**
     * @param code    异常码
     * @param message 对客文案
     * @param cause   原因，可为 null
     */
    public BusinessException(ExceptionCode code, String message, Throwable cause) {
        super(code, message, cause);
        this.data = null;
    }
}
