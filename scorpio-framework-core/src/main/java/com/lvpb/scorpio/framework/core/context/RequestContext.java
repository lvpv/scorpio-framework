package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 请求上下文（RequestInfo ThreadLocal）
 *
 * <p>由 web 模块 Filter 在请求入口 set、出口 clear；traceId 与
 * {@link TraceContext} 同源同值（RequestInfo.traceId 即签发结果快照）。
 * ThreadLocal 读写是每请求热路径，判空保留 {@code == null}，避免包装调用。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequestContext {

    /**
     * 请求信息持有器
     */
    private static final ThreadLocal<RequestInfo> HOLDER = new ThreadLocal<>();

    /**
     * 当前请求信息；非 Web 场景为 null。
     *
     * @return RequestInfo 或 null
     */
    public static @Nullable RequestInfo getRequestInfo() {
        return HOLDER.get();
    }

    /**
     * 当前 traceId（与 TraceContext 同源）；缺失为 null。
     *
     * @return traceId 或 null
     */
    public static @Nullable String getTraceId() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getTraceId();
    }

    /**
     * 客户端编码；缺失为 null。
     *
     * @return clientCode 或 null
     */
    public static @Nullable String getClientCode() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getClientCode();
    }

    /**
     * 客户端 IP；缺失为 null。
     *
     * @return clientIp 或 null
     */
    public static @Nullable String getClientIp() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getClientIp();
    }

    /**
     * User-Agent；缺失为 null。
     *
     * @return userAgent 或 null
     */
    public static @Nullable String getUserAgent() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getUserAgent();
    }

    /**
     * 语言环境；缺失为 null。
     *
     * @return locale 或 null
     */
    public static @Nullable String getLocale() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getLocale();
    }

    /**
     * 时区；缺失为 null。
     *
     * @return timezone 或 null
     */
    public static @Nullable String getTimezone() {
        RequestInfo info = HOLDER.get();
        return info == null ? null : info.getTimezone();
    }

    /**
     * 写入请求信息（框架内部：web Filter 入口）。
     *
     * @param requestInfo 请求信息；null 等同清除
     */
    @FrameworkInternal("仅 web 模块 Filter 与 ContextScope 恢复调用")
    public static void set(@Nullable RequestInfo requestInfo) {
        doWrite(requestInfo);
    }

    /**
     * 清除请求信息（框架内部：web Filter 出口）。
     */
    @FrameworkInternal("仅 web 模块 Filter 与 ContextScope 恢复调用")
    public static void clear() {
        doClear();
    }

    /**
     * 写入（包私有原子操作）。
     */
    static void doWrite(RequestInfo requestInfo) {
        if (requestInfo == null) {
            doClear();
            return;
        }
        HOLDER.set(requestInfo);
    }

    /**
     * 清除（包私有原子操作）。
     */
    static void doClear() {
        HOLDER.remove();
    }
}
