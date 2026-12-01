package com.lvpb.scorpio.framework.mq.registry;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 事件 payload 协议（27 号 Q8——独立 Jackson 3 零定制 mapper）
 *
 * <p><b>协议纪律</b>：事件 JSON 是对外协议（进 DB/Redis/将来进 RocketMQ），不做
 * JsonUtils 的 Long→String/时间格式化定制（那是 HTTP 出参域）——cache 独立
 * mapper 先例同款。任何标准 JSON 工具可直读直解。</p>
 *
 * <p><b>安全红线</b>（35 号 §5.12）：序列化失败=拒绝发布（发布点抛码，事务回滚）；
 * 日志只打 eventId/eventType/tenantId/traceId 四元，payload 永不进日志。</p>
 *
 * @author lvpb
 */
@Slf4j
public final class EventPayloadCodec {

    /**
     * 独立协议 mapper（零定制——与 JsonUtils 业务序列化治理分治）
     */
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private EventPayloadCodec() {
    }

    /**
     * 序列化事件（失败抛码——发布点拒绝，修"发了没人能解"）。
     *
     * @param event 事件
     * @return payload JSON
     */
    public static String serialize(DomainEvent event) {
        try {
            return MAPPER.writeValueAsString(event);
        } catch (Exception e) {
            log.error("[scorpio][mq] 事件序列化失败拒绝发布（eventId: {} | eventType: {}）: {}",
                    event.getEventId(), event.getEventType(), e.getMessage());
            throw new FrameworkException(MqReason.EVENT_SERIALIZATION_FAILED);
        }
    }

    /**
     * 反序列化（投递端消费——失败异常由调用方按毒消息语义处置：调度投递直接 DEAD）。
     *
     * @param payload    payload JSON
     * @param targetClass 目标事件类（Registry 映射）
     * @param <T>        事件类型
     * @return 事件对象
     */
    public static <T extends DomainEvent> T deserialize(String payload, Class<? extends DomainEvent> targetClass) {
        return (T) MAPPER.readValue(payload, targetClass);
    }

    /**
     * 载荷上限校验（超限抛码——事件带 ID 不带快照）。
     *
     * @param payload  payload JSON
     * @param maxBytes 上限字节
     */
    public static void checkSize(String payload, int maxBytes) {
        int size = payload.getBytes(StandardCharsets.UTF_8).length;
        if (size > maxBytes) {
            throw new FrameworkException(MqReason.EVENT_PAYLOAD_TOO_LARGE);
        }
    }

    /**
     * payload SHA-256（完整性入账——管理面排障校验用）。
     *
     * @param payload payload JSON
     * @return 十六进制摘要
     */
    public static String sha256(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

    /**
     * 观测日志四元（安全红线——payload 不进日志）。
     *
     * @param event 事件
     * @return 四元描述
     */
    public static String observeLine(DomainEvent event) {
        return "eventId=" + event.getEventId() + " | eventType=" + event.getEventType()
                + " | tenantId=" + event.getTenantId() + " | traceId=" + event.getTraceId();
    }

    /**
     * 类型码非空校验（RELIABLE/BROADCAST 序列化链前置——Q7 三态扫描的发布端防线）。
     *
     * @param event 事件
     */
    public static void requireEventType(DomainEvent event) {
        if (StrUtil.isBlank(event.getEventType())) {
            throw new FrameworkException(MqReason.EVENT_TYPE_MISSING);
        }
    }

    /**
     * 从裸 payload JSON 提取事件类型码（Stream/RocketMQ 消费端查注册表用——
     * 消息体只有 payload，需先提码再定位类反序列化）。
     *
     * @param payload payload JSON
     * @return 类型码；解析失败 null
     */
    public static @org.jspecify.annotations.Nullable String extractEventType(String payload) {
        try {
            return MAPPER.readTree(payload).path("eventType").asString(null);
        } catch (Exception e) {
            return null;
        }
    }
}
