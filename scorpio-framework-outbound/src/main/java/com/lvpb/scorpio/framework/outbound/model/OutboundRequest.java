package com.lvpb.scorpio.framework.outbound.model;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Map;

/**
 * 出站请求（业务唯一构造面）。
 *
 * <p>客户端<b>不自动重试</b>：连接失败不重放，GET 和 HEAD 也不循环。
 * 幂等重试与 Webhook 退避归调用方（通常经 mq）。</p>
 *
 * @param scene   出站场景（注册表内）
 * @param method  HTTP 方法（GET/HEAD/POST/PUT/PATCH/DELETE）
 * @param url     目标 URL
 * @param headers 附加头（危险头由客户端丢弃或拒绝）
 * @param body    请求体（null=无体；超限拒）
 * @param timeout 请求级整体超时（只能缩小不能放大）
 * @author lvpb
 * @since 2026-12-02
 */
public record OutboundRequest(
        String scene,
        String method,
        String url,
        @Nullable Map<String, String> headers,
        @Nullable byte[] body,
        @Nullable Duration timeout) {

    /**
     * 便捷构造（无体）。
     *
     * @param scene  场景
     * @param method 方法
     * @param url    目标
     * @return 请求
     */
    public static OutboundRequest of(String scene, String method, String url) {
        return new OutboundRequest(scene, method, url, null, null, null);
    }
}
