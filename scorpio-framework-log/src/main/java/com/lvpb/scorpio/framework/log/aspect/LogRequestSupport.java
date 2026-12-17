package com.lvpb.scorpio.framework.log.aspect;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 请求侧采集。无 Servlet 时用 {@link #NOOP}，有 web 时用 Servlet 实现。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public interface LogRequestSupport {

    LogRequestSupport NOOP = new LogRequestSupport() {
        @Override
        public boolean excluded(List<String> excludePaths) {
            return false;
        }

        @Override
        public LogRequestCollector.@Nullable Collected collect() {
            return null;
        }

        @Override
        public @Nullable String clientIp() {
            return null;
        }

        @Override
        public @Nullable String userAgent() {
            return null;
        }
    };

    /**
     * 当前请求路径是否在排除名单中。
     *
     * @param excludePaths 排除路径
     * @return 是否满足
     */
    boolean excluded(List<String> excludePaths);

    /**
     * 采集当前请求上的日志字段。
     *
     * @return 结果
     */
    LogRequestCollector.@Nullable Collected collect();

    /**
     * 返回当前请求的客户端 IP。
     *
     * @return 文本
     */
    @Nullable String clientIp();

    /**
     * 返回当前请求的 User-Agent。
     *
     * @return 文本
     */
    @Nullable String userAgent();
}
