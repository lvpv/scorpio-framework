package com.lvpb.scorpio.framework.core.event;

/**
 * 事件投递模式（Q-F1-13/14/15）
 *
 * @author lvpb
 */
public enum EventDeliveryMode {

    /**
     * 本地即时投递（进程内，无跨实例语义）
     */
    LOCAL,

    /**
     * 可靠投递（落库/落MQ，事务提交后发送；需 scorpio-framework-mq，否则 EVENT_RELIABLE_NOT_SUPPORTED）
     */
    RELIABLE,

    /**
     * 广播投递（全部实例各收一份）
     */
    BROADCAST,

    /**
     * 延迟投递（指定延迟后发送）
     */
    DELAYED
}
