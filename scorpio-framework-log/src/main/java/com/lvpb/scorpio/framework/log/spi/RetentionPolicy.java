package com.lvpb.scorpio.framework.log.spi;

import java.time.Duration;

/**
 * 日志留存策略（SPI 只出策略常量，清理任务归 system 层编排）。
 *
 * <p>只提供三类日志的缺省留存期。删除和归档由存储实现决定。本模块不编排清理任务，也不依赖 job。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface RetentionPolicy {

    /**
     * 操作日志留存期（缺省 180 天——高频大体量，短留存控体积）
     */
    Duration OPERATION_RETENTION = Duration.ofDays(180);

    /**
     * 登录日志留存期（缺省 365 天——等保登录轨迹要求）
     */
    Duration LOGIN_RETENTION = Duration.ofDays(365);

    /**
     * 安全日志留存期（缺省 365 天——安全事件追溯要求）
     */
    Duration SECURITY_RETENTION = Duration.ofDays(365);
}
