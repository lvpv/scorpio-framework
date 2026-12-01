package com.lvpb.scorpio.framework.log.annotation;

/**
 * 日志投递模式（39 号 Q4——36 号卡 5.5 三态）。
 *
 * @author lvpb
 */
public enum LogDeliveryMode {

    /**
     * 跟随配置（注解缺省值——解析为 scorpio.log.operation.default-delivery；
     * 批 3 集成期修正：批 1 缺省直锚 ASYNC 与"缺省空=用模块配置"的
     * javadoc 意图不符，加本值兑现配置跟随语义）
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
