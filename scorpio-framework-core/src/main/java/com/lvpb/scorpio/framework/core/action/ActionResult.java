package com.lvpb.scorpio.framework.core.action;

import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 统一响应体：code / message / data / traceId。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@NoArgsConstructor
public class ActionResult<T> {

    /** 成功码（200） */
    public static final long SUCCESS_CODE = CommonConstants.SUCCESS_CODE;

    /** 成功默认消息 */
    public static final String SUCCESS_MESSAGE = CommonConstants.SUCCESS_MESSAGE;

    /** 响应码：200=成功；失败=11 位异常码 */
    private long code;

    /** 响应消息 */
    private String message;

    /** 响应数据；无数据时为 null */
    private @Nullable T data;

    /** 链路追踪 ID；未签发时为 null */
    private @Nullable String traceId;

    /**
     * 成功（无数据）。
     *
     * @param <T> 数据类型
     * @return 成功响应
     */
    public static <T> ActionResult<T> success() {
        return build(SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    /**
     * 成功（带数据）。
     *
     * @param data 数据，可为 null
     * @param <T>  数据类型
     * @return 成功响应
     */
    public static <T> ActionResult<T> success(@Nullable T data) {
        return build(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    /**
     * 成功（自定义消息 + 数据）。
     *
     * @param message 消息
     * @param data    数据，可为 null
     * @param <T>     数据类型
     * @return 成功响应
     */
    public static <T> ActionResult<T> success(@NonNull String message, @Nullable T data) {
        return build(SUCCESS_CODE, message, data);
    }

    /**
     * 失败（异常码，消息取默认文案）。
     *
     * @param code 异常码
     * @param <T>  数据类型
     * @return 失败响应
     */
    public static <T> ActionResult<T> error(@NonNull ExceptionCode code) {
        return build(code.code(), code.message(), null);
    }

    /**
     * 失败（自定义码 + 消息）。
     *
     * @param code    响应码（11 位异常码）
     * @param message 消息
     * @param <T>     数据类型
     * @return 失败响应
     */
    public static <T> ActionResult<T> error(long code, @NonNull String message) {
        return build(code, message, null);
    }

    /**
     * 全参构建；统一从 {@link TraceContext} 填充 traceId。
     *
     * @param code    响应码
     * @param message 消息
     * @param data    数据，可为 null
     * @param <T>     数据类型
     * @return 响应体
     */
    public static <T> ActionResult<T> build(long code, @NonNull String message, @Nullable T data) {
        ActionResult<T> result = new ActionResult<>();
        result.code = code;
        result.message = message;
        result.data = data;
        result.traceId = TraceContext.getTraceId();
        return result;
    }

    /**
     * 是否成功（code == 200）。
     *
     * @return 成功返回 true
     */
    public boolean isSuccess() {
        return code == SUCCESS_CODE;
    }
}
