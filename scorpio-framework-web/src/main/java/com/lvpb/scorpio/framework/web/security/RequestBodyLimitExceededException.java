package com.lvpb.scorpio.framework.web.security;

import java.io.IOException;
import java.io.Serial;

/**
 * 请求体读取超限的类型标记。累计读取超过 {@code scorpio.web.max-body-size} 时抛出，用来拦住没有 Content-Length 的请求。
 *
 * <p>Spring 会把它包进 {@code HttpMessageNotReadableException}。全局异常处理认出本类型后返回 HTTP 413，而不是 400。
 * 异常消息只进日志，不进响应体。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class RequestBodyLimitExceededException extends IOException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 以上限字节数构造（消息仅入日志，不进响应体）。
     *
     * @param maxBytes 上限字节数
     */
    public RequestBodyLimitExceededException(long maxBytes) {
        super("请求体读取超过上限 " + maxBytes + " 字节（LimitedInputStream 封顶拦截）");
    }
}
