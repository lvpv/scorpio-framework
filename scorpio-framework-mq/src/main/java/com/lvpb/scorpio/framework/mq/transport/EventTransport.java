package com.lvpb.scorpio.framework.mq.transport;

import com.lvpb.scorpio.framework.core.event.DomainEvent;

/**
 * 事件投递通道 SPI（27 号追加裁决——三层阶梯：local/redis/queue）
 *
 * <p><b>契约</b>：deliver 抛异常 = 本条投递失败（账本走退避重试/死信）；
 * 正常返回 = 投递成功（账本 DELIVERED）。</p>
 *
 * <p><b>三层送达语义</b>（Q-追加裁决冻结）：</p>
 * <ul>
 *   <li><b>LocalEventTransport</b>：投递=恢复上下文+发本实例 Spring 事件——
 *       监听器全成功才成功（账本全套状态机）</li>
 *   <li><b>RedisStreamTransport</b>：投递=写 Redis Stream 成功（送达可靠）；
 *       消费端处理尽力而为（XACK+ERROR，无死信管理面——文档红线）</li>
 *   <li><b>RocketMqTransport</b>：投递=发 broker 成功；消费失败由 RocketMQ
 *       原生重试 16 次+DLQ（专业机制不重造）</li>
 * </ul>
 *
 * <p><b>可让渡</b>：业务注册本接口 Bean 即覆盖默认（rabbitmq/kafka 扩展姿势）。</p>
 *
 * @author lvpb
 */
public interface EventTransport {

    /**
     * 投递一条已反序列化的事件（调度器逐条调用——一条失败不影响批内其他条）。
     *
     * @param event 事件对象
     */
    void deliver(DomainEvent event);
}
