package com.lvpb.scorpio.framework.web.security;

import java.io.IOException;
import java.io.Serial;

/**
 * 请求体读取超限异常（RequestBodyLimitFilter 第二防线内部标记）
 *
 * <p>由 {@code RequestBodyLimitFilter} 的 LimitedInputStream 在累计读取超过
 * {@code scorpio.web.max-body-size} 时抛出——专防分块传输（chunked）绕过
 * Content-Length 预检（W-已6）。抛出后经 Spring 消息转换器包装为
 * {@code HttpMessageNotReadableException} 上抛，由 GlobalExceptionHandler
 * 嗅探本类型改判 HTTP 413 + REQUEST_BODY_TOO_LARGE（而非 400）。</p>
 *
 * <p>刻意不对外暴露超限细节：本异常仅作类型标记，消息不进入响应体。</p>
 *
 * @author lvpb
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
