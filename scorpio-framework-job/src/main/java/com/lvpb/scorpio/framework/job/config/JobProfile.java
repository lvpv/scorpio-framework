package com.lvpb.scorpio.framework.job.config;

import org.springframework.util.StringUtils;

/**
 * job 分档：memory 默认开箱；jdbc 须显式打开并由使用方自备 Store / DataSource。
 *
 * @author lvpb
 * @since 2026-12-14
 */
public enum JobProfile {

    /** RAM Quartz + 进程内台账（重启即丢） */
    MEMORY,

    /** JDBC Quartz JobStore + 持久化台账 SPI */
    JDBC;

    /**
     * @param raw 配置串
     * @return 分档；空或缺省 memory
     */
    public static JobProfile from(String raw) {
        if ((!StringUtils.hasText(raw)) || "memory".equalsIgnoreCase(raw.trim())) {
            return MEMORY;
        }
        if ("jdbc".equalsIgnoreCase(raw.trim())) {
            return JDBC;
        }
        throw new IllegalArgumentException("scorpio.job.profile 仅支持 memory|jdbc: " + raw);
    }
}
