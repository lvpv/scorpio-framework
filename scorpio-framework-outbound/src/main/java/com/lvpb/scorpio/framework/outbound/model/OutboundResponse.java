package com.lvpb.scorpio.framework.outbound.model;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 出站响应（29 号批 2——状态+头+体，大小超限已拦）。
 *
 * @param statusCode HTTP 状态码
 * @param headers    响应头（不可变快照）
 * @param body       响应体（null=空体）
 * @author lvpb
 */
public record OutboundResponse(
        int statusCode,
        Map<String, String> headers,
        @Nullable byte[] body) {

    /**
     * 是否成功（2xx）。
     *
     * @return true 2xx
     */
    public boolean isSuccessful() {
        return statusCode >= 200 && statusCode < 300;
    }

    /**
     * 体转字符串（UTF-8 心智）。
     *
     * @return body 字符串；空体空串
     */
    public String bodyAsString() {
        return ObjectUtil.isNull(body) ? "" : new String(body, java.nio.charset.StandardCharsets.UTF_8);
    }
}
