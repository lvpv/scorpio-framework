package com.lvpb.scorpio.framework.mq.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * mq 机制失败原因。
 *
 * <p>可靠设施未启用时的运行时拒绝仍用
 * {@code CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED}（10000005001，BusinessException）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum MqReason implements FrameworkReason {

    /** 发布时事件类型码缺失 */
    EVENT_TYPE_MISSING("事件类型码缺失——RELIABLE/BROADCAST 投递需要 @DomainEventType 注解"),

    /** 启动扫描类型码冲突 */
    EVENT_TYPE_DUPLICATE("事件类型码冲突——同一类型码存在多个事件类"),

    /** payload 序列化失败 */
    EVENT_SERIALIZATION_FAILED("事件序列化失败——请检查事件字段类型与 Jackson 契约"),

    /** payload 超限 */
    EVENT_PAYLOAD_TOO_LARGE("事件载荷超过上限——事件应携带 ID 引用而非数据快照"),

    /** 延迟时长非正 */
    EVENT_DELAY_INVALID("延迟投递的 delay 必须为正时长"),

    /** 可靠档没有 OutboxStore */
    EVENT_OUTBOX_STORE_REQUIRED("可靠投递未启用或未提供 OutboxStore"),

    /** 配置的 Transport 不可用 */
    EVENT_TRANSPORT_UNAVAILABLE("配置的事件投递通道不可用——请检查 scorpio.mq.transport 与对应依赖在场"),

    /** 可靠档还不能把 Redis/Rocket 写出当成送达 */
    EVENT_RELIABLE_REMOTE_ACK_REQUIRED(
            "可靠投递在对端 ack 能回写同一 Outbox 行之前，只允许 transport=local"),

    /** 广播通道异常 */
    EVENT_BROADCAST_FAILED("事件广播通道异常"),

    /** 广播开关关闭 */
    EVENT_BROADCAST_DISABLED("广播未启用，不能向全部实例广播"),

    /** 发布期注册校验 */
    EVENT_TYPE_NOT_REGISTERED("事件类型未注册——请将事件类所在包配置到 scorpio.mq.event-packages");

    private final String message;

    MqReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "mq";
    }

    /**
     * 返回原因码。
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回默认说明。
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
