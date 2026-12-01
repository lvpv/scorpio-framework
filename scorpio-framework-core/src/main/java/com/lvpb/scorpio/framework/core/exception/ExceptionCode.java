package com.lvpb.scorpio.framework.core.exception;

/**
 * 对外异常码契约（11 位：{@code 10 + AAA + BBB + CCC}）。
 * 仅用于调用方可见的协议/业务结果，不用于机制失败。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface ExceptionCode {

    /**
     * @return 11 位异常码
     */
    long code();

    /**
     * @return 默认可读消息
     */
    String message();

    /**
     * @return HTTP 状态；默认 200（业务错误落 body）
     */
    default int httpStatus() {
        return 200;
    }
}
