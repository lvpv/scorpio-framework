package com.lvpb.scorpio.framework.mq.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * mq 机制失败原因（非对外 11 位码——启动/发布契约校验）。
 *
 * <p>可靠设施缺席的运行时拒绝复用
 * {@code CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED}（BusinessException），
 * 不在本枚举重复设因。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum MqReason implements FrameworkReason {

    /** 发布时事件类型码缺失（RELIABLE/BROADCAST 需序列化） */
    EVENT_TYPE_MISSING("事件类型码缺失——RELIABLE/BROADCAST 投递需要 @DomainEventType 注解"),

    /** 启动扫描类型码冲突 */
    EVENT_TYPE_DUPLICATE("事件类型码冲突——同一类型码存在多个事件类"),

    /** payload 序列化失败 */
    EVENT_SERIALIZATION_FAILED("事件序列化失败——请检查事件字段类型与 Jackson 契约"),

    /** payload 超限 */
    EVENT_PAYLOAD_TOO_LARGE("事件载荷超过上限——事件应携带 ID 引用而非数据快照"),

    /** 延迟时长非正 */
    EVENT_DELAY_INVALID("延迟投递的 delay 必须为正时长"),

    /** outbox.enabled=true 且无 OutboxStore */
    EVENT_OUTBOX_STORE_REQUIRED(
            "可靠事件设施缺失——已声明 scorpio.mq.outbox.enabled=true 但无 OutboxStore："
                    + "请由能力中心提供账本实现或注册自定义 Store Bean"),

    /** 配置的 Transport 不可用 */
    EVENT_TRANSPORT_UNAVAILABLE("配置的事件投递通道不可用——请检查 scorpio.mq.transport 与对应依赖在场"),

    /** 广播通道异常（已降级本地一发——保留原因码供日志/度量） */
    EVENT_BROADCAST_FAILED("事件广播通道异常——已降级本地投递"),

    /** 发布期注册校验 */
    EVENT_TYPE_NOT_REGISTERED("事件类型未注册——请将事件类所在包配置到 scorpio.mq.event-packages");

    private final String message;

    MqReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "mq";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
