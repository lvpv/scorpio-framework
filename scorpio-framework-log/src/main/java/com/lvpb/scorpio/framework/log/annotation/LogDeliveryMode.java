package com.lvpb.scorpio.framework.log.annotation;

/**
 * 日志投递模式（三态）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum LogDeliveryMode {

    /**
     * 跟随模块配置 {@code scorpio.log.operation.default-delivery}。
     */
    DEFAULT,

    /**
     * 业务线程同步直写（极高风险——同事务审计语义，失败可阻断业务）
     */
    SYNC,

    /**
     * 有界队列+批量写入（普通操作日志缺省——队列满降级同步不静默丢）
     */
    ASYNC,

    /**
     * mq Outbox 可靠投递（登录/安全/权限变更缺省——进程崩溃可恢复；
     * mq 缺席时降级 ASYNC+WARN）
     */
    RELIABLE
}
