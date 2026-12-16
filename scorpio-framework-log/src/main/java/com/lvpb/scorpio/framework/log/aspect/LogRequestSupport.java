package com.lvpb.scorpio.framework.log.aspect;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 请求侧采集。无 Servlet 时用 {@link #NOOP}，有 web 时用 Servlet 实现。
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

    boolean excluded(List<String> excludePaths);

    LogRequestCollector.@Nullable Collected collect();

    @Nullable String clientIp();

    @Nullable String userAgent();
}
