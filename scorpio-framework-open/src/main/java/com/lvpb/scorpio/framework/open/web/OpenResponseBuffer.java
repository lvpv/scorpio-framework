package com.lvpb.scorpio.framework.open.web;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * 幂等响应缓冲（一边写给客户端，一边留下状态码、Content-Type 与字节供快照）。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public class OpenResponseBuffer extends HttpServletResponseWrapper {

    private final ByteArrayOutputStream copy = new ByteArrayOutputStream();
    private int status = 200;
    private @Nullable ServletOutputStream stream;
    private @Nullable PrintWriter writer;

    /**
     * 包装原始响应。
     *
     * @param response 原始响应
     */
    public OpenResponseBuffer(HttpServletResponse response) {
        super(response);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param sc 安全上下文
     */
    @Override
    public void setStatus(int sc) {
        this.status = sc;
        super.setStatus(sc);
    }

    /**
     * 把错误写回响应。
     *
     * {@inheritDoc}
     *
     * @param sc 安全上下文
     */
    @Override
    public void sendError(int sc) throws IOException {
        this.status = sc;
        super.sendError(sc);
    }

    /**
     * 把错误写回响应。
     *
     * {@inheritDoc}
     *
     * @param sc 安全上下文
     * @param msg 消息
     */
    @Override
    public void sendError(int sc, String msg) throws IOException {
        this.status = sc;
        super.sendError(sc, msg);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getStatus() {
        return status;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        if (Objects.isNull(stream)) {
            ServletOutputStream original = super.getOutputStream();
            stream = new ServletOutputStream() {
                /**
                 * 依赖是否已就绪。
                 *
                 * {@inheritDoc}
                 *
                 * @return 是否成立
                 */
                @Override
                public boolean isReady() {
                    return original.isReady();
                }

                /**
                 * 按接口约定实现。
                 *
                 * {@inheritDoc}
                 *
                 * @param listener 监听器
                 */
                @Override
                public void setWriteListener(WriteListener listener) {
                    original.setWriteListener(listener);
                }

                /**
                 * 写入响应或输出。
                 *
                 * {@inheritDoc}
                 *
                 * @param b 另一方
                 */
                @Override
                public void write(int b) throws IOException {
                    copy.write(b);
                    original.write(b);
                }

                /**
                 * 写入响应或输出。
                 *
                 * {@inheritDoc}
                 *
                 * @param b 另一方
                 * @param off 偏移
                 * @param len 长度
                 */
                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    copy.write(b, off, len);
                    original.write(b, off, len);
                }
            };
        }
        return stream;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public PrintWriter getWriter() throws IOException {
        if (Objects.isNull(writer)) {
            writer = new PrintWriter(new OutputStreamWriter(getOutputStream(), StandardCharsets.UTF_8), false);
        }
        return writer;
    }

    /**
     * 已写出的状态码。
     *
     * @return HTTP 状态
     */
    public int status() {
        return status;
    }

    /**
     * 响应字节（先刷 writer）。
     *
     * @return 副本
     */
    public byte[] body() {
        if (Objects.nonNull(writer)) {
            writer.flush();
        }
        return copy.toByteArray();
    }
}
