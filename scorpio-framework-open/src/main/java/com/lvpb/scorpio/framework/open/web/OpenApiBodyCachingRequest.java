package com.lvpb.scorpio.framework.open.web;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.jspecify.annotations.NonNull;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 开放请求 body 预读回放包装（验签 body 摘要的实现基础）
 *
 * <p>不用 {@code ContentCachingRequestWrapper}：它要等有人读过 body 才有缓存，
 * 而开放 Filter 在进入业务之前就要计算 body 摘要。
 * 本包装构造即预读全量（上限 1MB）并回放——body 摘要真实入签，防签名与体
 * 分离篡改；Controller 可正常读（无限次回放）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class OpenApiBodyCachingRequest extends HttpServletRequestWrapper {

    /**
     * body 预读上限（与 protection body 缓存 Filter 同款 1MB——超限按空体摘要拒绝）
     */
    public static final int MAX_BODY_BYTES = 1024 * 1024;

    private final byte[] cachedBody;
    private final boolean overflowed;

    /**
     * 构造即预读全量 body。
     *
     * @param request 原请求
     * @throws IOException 预读失败
     */
    public OpenApiBodyCachingRequest(@NonNull HttpServletRequest request) throws IOException {
        super(request);
        byte[] read = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        this.overflowed = read.length > MAX_BODY_BYTES;
        this.cachedBody = overflowed ? new byte[0] : read;
    }

    /**
     * 预读超限标志（完整——Filter 显式拒而非空体进验签模糊错）。
     *
     * @return true 超过 MAX_BODY_BYTES
     */
    public boolean isOverflowed() {
        return overflowed;
    }

    /**
     * 预读缓存体（验签摘要源）。
     *
     * @return body 字节（超限为空数组——上层按空体拒绝）
     */
    public byte[] cachedBody() {
        return cachedBody;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream buffer = new ByteArrayInputStream(cachedBody);
        return new ServletInputStream() {
            /**
             * 按接口约定实现。
             *
             * {@inheritDoc}
             *
             * @return 是否成立
             */
            @Override
            public boolean isFinished() {
                return buffer.available() == 0;
            }

            /**
             * 依赖是否已就绪。
             *
             * {@inheritDoc}
             *
             * @return 是否成立
             */
            @Override
            public boolean isReady() {
                return true;
            }

            /**
             * 按接口约定实现。
             *
             * {@inheritDoc}
             *
             * @param listener 监听器
             */
            @Override
            public void setReadListener(ReadListener listener) {
                // 同步读——无异步监听需求
            }

            /**
             * 按接口约定实现。
             *
             * {@inheritDoc}
             *
             * @return 数值
             */
            @Override
            public int read() {
                return buffer.read();
            }
        };
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
    }
}
