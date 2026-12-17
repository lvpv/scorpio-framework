package com.lvpb.scorpio.framework.core.context;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 请求信息快照（不可变，由 web 模块 Filter 入口填充）
 *
 * <p>字段：traceId（单概念，与 {@link TraceContext} 同源）/ clientCode / clientIp
 * / userAgent / locale / timezone。web 的 TraceFilter 负责 traceId 签发与透传，
 * RequestInfo 持有本次请求的完整元信息。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
@Builder
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class RequestInfo {

    /**
     * 链路追踪 ID（允许 null，不自动编造）
     */
    private final String traceId;

    /**
     * 客户端编码（开放平台/小程序标识）
     */
    private final String clientCode;

    /**
     * 客户端 IP（web 模块解析 X-Forwarded-For 后填充）
     */
    private final String clientIp;

    /**
     * User-Agent
     */
    private final String userAgent;

    /**
     * 语言环境（如 zh-CN）
     */
    private final String locale;

    /**
     * 时区（如 Asia/Shanghai）
     */
    private final String timezone;
}
