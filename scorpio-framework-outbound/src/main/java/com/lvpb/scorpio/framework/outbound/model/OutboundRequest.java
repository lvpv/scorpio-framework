package com.lvpb.scorpio.framework.outbound.model;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Map;

/**
 * 出站请求（29 号批 2——业务唯一构造面）。
 *
 * @param scene       出站场景（Q4 注册表内）
 * @param method      HTTP 方法大写（GET/POST/PUT/PATCH/DELETE/HEAD）
 * @param url         目标 URL（拒绝清单见 UrlNormalizer）
 * @param headers     附加头（危险头由客户端拦截——Content-Length/Host/Connection 等）
 * @param body        请求体（null=无体；大小超限拒）
 * @param timeout     请求级整体超时（只能缩小不能放大——超过 callTimeout 按 callTimeout）
 * @param retryPolicy 重试声明（Q8——缺省不重试）
 * @author lvpb
 */
public record OutboundRequest(
        String scene,
        String method,
        String url,
        @Nullable Map<String, String> headers,
        @Nullable byte[] body,
        @Nullable Duration timeout,
        @Nullable OutboundRetryPolicy retryPolicy) {

    /**
     * 便捷构造（无体无重试）。
     *
     * @param scene  场景
     * @param method 方法
     * @param url    目标
     * @return 请求
     */
    public static OutboundRequest of(String scene, String method, String url) {
        return new OutboundRequest(scene, method, url, null, null, null, null);
    }
}
