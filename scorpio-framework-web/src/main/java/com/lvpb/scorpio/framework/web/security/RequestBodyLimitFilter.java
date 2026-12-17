package com.lvpb.scorpio.framework.web.security;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.unit.DataSize;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 限制请求体大小，配置项 {@code scorpio.web.max-body-size}。
 *
 * <p>{@code Content-Length} 超限直接返回 HTTP 413 和 {@link ActionResult}。
 * 无长度或声明不实时，读取流累计超限抛 {@link RequestBodyLimitExceededException}，由全局异常处理改判 413。</p>
 *
 * <p>multipart 不经过本过滤器。{@code application/x-www-form-urlencoded} 由容器 {@code maxPostSize} 限制。
 * 本类只包装 {@code getInputStream}，不包装 {@code getReader}。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Order(RequestBodyLimitFilter.FILTER_ORDER)
public class RequestBodyLimitFilter extends OncePerRequestFilter {

    /**
     * Filter 顺序（SecurityHeaderFilter 之后）
     */
    public static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 30;

    /**
     * multipart 主类型前缀（跳过请求体限制——文件上传由 multipart 配置治理）
     */
    private static final String MULTIPART_PREFIX = "multipart/";

    /**
     * JSON 响应字符集后缀
     */
    private static final String JSON_CHARSET_SUFFIX = ";charset=" + CommonConstants.UTF8;

    /**
     * 日志
     */
    private static final Logger log = LoggerFactory.getLogger(RequestBodyLimitFilter.class);

    /**
     * 请求体上限（装配期注入快照）
     */
    private final long maxBytes;

    /**
     * 以上限构造。
     *
     * @param maxBodySize 请求体上限（DataSize，来自 scorpio.web.max-body-size）
     */
    public RequestBodyLimitFilter(@NonNull DataSize maxBodySize) {
        this.maxBytes = maxBodySize.toBytes();
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        if (isMultipart(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        // 防线一：Content-Length 预检（-1 表示未知/分块，放行给防线二）
        if (request.getContentLengthLong() > maxBytes) {
            rejectTooLarge(request, response);
            return;
        }
        // 防线二：读取封顶（包装流计数，防分块绕过）
        filterChain.doFilter(new LimitedBodyRequest(request, maxBytes), response);
    }

    /**
     * multipart 判定（multipart/form-data 等）。
     */
    private boolean isMultipart(@NonNull HttpServletRequest request) {
        String contentType = request.getContentType();
        return Objects.nonNull(contentType)
                && contentType.regionMatches(true, 0, MULTIPART_PREFIX, 0, MULTIPART_PREFIX.length());
    }

    /**
     * 防线一拒绝：HTTP 413 + 统一 ActionResult JSON（请求路径入日志，响应体不含）。
     */
    private void rejectTooLarge(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response) throws IOException {
        log.warn("[scorpio] 请求体超过上限 {} 字节，拒绝 413：{} {}",
                maxBytes, request.getMethod(), request.getRequestURI());
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE + JSON_CHARSET_SUFFIX);
        response.getWriter().write(JsonUtils.toJson(ActionResult.error(CoreExceptionCode.REQUEST_BODY_TOO_LARGE)));
    }

    /**
     * 包装请求：getInputStream 返回封顶计数流（防线二；包装流缓存——
     * 多次调用共享同一计数器，避免重复取流各自计数绕过封顶）。
     */
    private static final class LimitedBodyRequest extends HttpServletRequestWrapper {

        /**
         * 上限字节数
         */
        private final long maxBytes;

        /**
         * 封顶流缓存（单请求生命周期内重复 getInputStream 共享计数器）
         */
        private @Nullable ServletInputStream limitedStream;

        LimitedBodyRequest(@NonNull HttpServletRequest request, long maxBytes) {
            super(request);
            this.maxBytes = maxBytes;
        }

        /**
         * 返回带计数的输入流。同一请求内重复调用共享计数，避免各自从零累计。
         *
         * @return 封顶输入流
         * @throws IOException 读取底层流失败
         */
        @Override
        public @NonNull ServletInputStream getInputStream() throws IOException {
            if (Objects.isNull(limitedStream)) {
                limitedStream = new LimitedServletInputStream(super.getInputStream(), maxBytes);
            }
            return limitedStream;
        }
    }

    /**
     * 封顶计数流：累计读取超过上限抛 RequestBodyLimitExceededException（改判 413 的标记）。
     */
    private static final class LimitedServletInputStream extends ServletInputStream {

        /**
         * 底层流
         */
        private final ServletInputStream delegate;

        /**
         * 上限字节数
         */
        private final long maxBytes;

        /**
         * 已读取字节数
         */
        private long bytesRead = 0L;

        LimitedServletInputStream(@NonNull ServletInputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int b = delegate.read();
            countRead(b == -1 ? 0 : 1);
            return b;
        }

        @Override
        public int read(byte @NonNull [] b, int off, int len) throws IOException {
            int n = delegate.read(b, off, len);
            countRead(Math.max(n, 0));
            return n;
        }

        @Override
        public long skip(long n) throws IOException {
            long skipped = delegate.skip(n);
            countRead(skipped);
            return skipped;
        }

        @Override
        public int available() throws IOException {
            return delegate.available();
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(@NonNull ReadListener readListener) {
            delegate.setReadListener(readListener);
        }

        /**
         * 计数并在超限时抛标记异常（累计恰好 maxBytes 合法，第 maxBytes+1 字节触发）；
         * 入参 long：skip 路径可能跳过超过 int 范围的字节数。
         */
        private void countRead(long n) throws IOException {
            if (n <= 0) {
                return;
            }
            bytesRead += n;
            if (bytesRead > maxBytes) {
                throw new RequestBodyLimitExceededException(maxBytes);
            }
        }
    }
}
