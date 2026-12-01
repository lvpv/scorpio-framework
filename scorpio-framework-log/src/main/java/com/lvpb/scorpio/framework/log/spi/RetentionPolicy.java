package com.lvpb.scorpio.framework.log.spi;

import java.time.Duration;

/**
 * 日志留存策略（39 号 Q6——SPI 只出策略常量，清理任务归 system 层编排）。
 *
 * <p><b>边界裁决</b>：留存清理是存储侧运维动作（DELETE/CDC/归档方式
 * 由实现方定），框架不编排定时任务（job 是 optional 依赖——log 不反向
 * 依赖 job）；本接口仅锚定三类日志的缺省留存期，供 system 层清理任务
 * 与合规审计对齐。</p>
 *
 * @author lvpb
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
