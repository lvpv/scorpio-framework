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

/**
 * 幂等响应缓冲（一边写给客户端，一边留下状态码、Content-Type 与字节供快照）。
 *
 * @author lvpb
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

    @Override
    public void setStatus(int sc) {
        this.status = sc;
        super.setStatus(sc);
    }

    @Override
    public void sendError(int sc) throws IOException {
        this.status = sc;
        super.sendError(sc);
    }

    @Override
    public void sendError(int sc, String msg) throws IOException {
        this.status = sc;
        super.sendError(sc, msg);
    }

    @Override
    public int getStatus() {
        return status;
    }

    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        if (stream == null) {
            ServletOutputStream original = super.getOutputStream();
            stream = new ServletOutputStream() {
                @Override
                public boolean isReady() {
                    return original.isReady();
                }

                @Override
                public void setWriteListener(WriteListener listener) {
                    original.setWriteListener(listener);
                }

                @Override
                public void write(int b) throws IOException {
                    copy.write(b);
                    original.write(b);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    copy.write(b, off, len);
                    original.write(b, off, len);
                }
            };
        }
        return stream;
    }

    @Override
    public PrintWriter getWriter() throws IOException {
        if (writer == null) {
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
        if (writer != null) {
            writer.flush();
        }
        return copy.toByteArray();
    }
}
