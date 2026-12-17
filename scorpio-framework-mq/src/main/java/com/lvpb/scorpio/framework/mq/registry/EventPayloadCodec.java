package com.lvpb.scorpio.framework.mq.registry;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.Digests;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * 事件 payload 协议（独立 Jackson 3 mapper，含 null 字段）。
 *
 * <p>身份字段在序列化时显式写出。反序列化后调用
 * {@link DomainEvent#rehydrateIdentity}，避免无参构造重新签发。
 * 不走 {@code JsonUtils}：那边的时间格式是 {@code yyyy-MM-dd HH:mm:ss}，会截断纳秒，
 * 事件身份往返要求 timestamp 原样。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public final class EventPayloadCodec {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    /**
     * 协议 mapper。时间用 ISO-8601，不做 HTTP 出参的 Long→String 改写。null 不省略。
     */
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(javaTimeModule())
            .build();

    private EventPayloadCodec() {
    }

    /**
     * 序列化事件。身份字段（含 null 租户）一定出现在 JSON 里。
     *
     * @param event 事件
     * @return payload JSON
     */
    public static String serialize(DomainEvent event) {
        try {
            ObjectNode node = (ObjectNode) MAPPER.valueToTree(event);
            writeIdentity(node, event);
            return MAPPER.writeValueAsString(node);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[scorpio][mq] 事件序列化失败拒绝发布（eventId: {} | eventType: {}）: {}",
                    event.getEventId(), event.getEventType(), ex.getMessage());
            throw new FrameworkException(MqReason.EVENT_SERIALIZATION_FAILED);
        }
    }

    /**
     * 反序列化后用 JSON 里的身份覆盖构造期默认值。
     *
     * @param payload     payload JSON
     * @param targetClass 目标事件类
     * @param <T>         事件类型
     * @return 事件对象
     */
    public static <T extends DomainEvent> T deserialize(String payload, Class<? extends DomainEvent> targetClass) {
        JsonNode tree = MAPPER.readTree(payload);
        T event = MAPPER.readValue(payload, MAPPER.constructType(targetClass));
        event.rehydrateIdentity(
                text(tree, "eventId"),
                longOrNull(tree, "tenantId"),
                longOrNull(tree, "userId"),
                text(tree, "traceId"),
                timestamp(tree),
                text(tree, "eventType"),
                intOrNull(tree, "eventVersion"));
        return event;
    }

    /**
     * 载荷上限校验。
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
     * payload SHA-256。
     *
     * @param payload payload JSON
     * @return 十六进制摘要
     */
    public static String sha256(String payload) {
        return Digests.sha256(payload);
    }

    /**
     * 观测日志四元（payload 不进日志）。
     *
     * @param event 事件
     * @return 四元描述
     */
    public static String observeLine(DomainEvent event) {
        return "eventId=" + event.getEventId() + " | eventType=" + event.getEventType()
                + " | tenantId=" + event.getTenantId() + " | traceId=" + event.getTraceId();
    }

    /**
     * 类型码非空校验。
     *
     * @param event 事件
     */
    public static void requireEventType(DomainEvent event) {
        if ((!StringUtils.hasText(event.getEventType()))) {
            throw new FrameworkException(MqReason.EVENT_TYPE_MISSING);
        }
    }

    /**
     * 从裸 payload 提取事件类型码。
     *
     * @param payload payload JSON
     * @return 类型码；解析失败 null
     */
    public static @Nullable String extractEventType(String payload) {
        try {
            return text(MAPPER.readTree(payload), "eventType");
        } catch (Exception ex) {
            return null;
        }
    }

    private static void writeIdentity(ObjectNode node, DomainEvent event) {
        putText(node, "eventId", event.getEventId());
        putLong(node, "tenantId", event.getTenantId());
        putLong(node, "userId", event.getUserId());
        putText(node, "traceId", event.getTraceId());
        if (Objects.isNull(event.getTimestamp())) {
            node.putNull("timestamp");
        } else {
            node.put("timestamp", event.getTimestamp().format(TIMESTAMP));
        }
        putText(node, "eventType", event.getEventType());
        if (Objects.isNull(event.getEventVersion())) {
            node.putNull("eventVersion");
        } else {
            node.put("eventVersion", event.getEventVersion());
        }
    }

    private static void putText(ObjectNode node, String field, @Nullable String value) {
        if (Objects.isNull(value)) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private static void putLong(ObjectNode node, String field, @Nullable Long value) {
        if (Objects.isNull(value)) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private static @Nullable String text(JsonNode tree, String field) {
        JsonNode node = tree.path(field);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asString();
        return (Objects.isNull(value) || value.isEmpty()) ? null : value;
    }

    private static @Nullable Long longOrNull(JsonNode tree, String field) {
        JsonNode node = tree.path(field);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.asLong();
    }

    private static @Nullable Integer intOrNull(JsonNode tree, String field) {
        JsonNode node = tree.path(field);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.asInt();
    }

    private static @Nullable LocalDateTime timestamp(JsonNode tree) {
        String value = text(tree, "timestamp");
        if (Objects.isNull(value)) {
            return null;
        }
        return LocalDateTime.parse(value, TIMESTAMP);
    }

    private static SimpleModule javaTimeModule() {
        SimpleModule module = new SimpleModule("scorpio-mq-event-time");
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(TIMESTAMP));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(TIMESTAMP));
        return module;
    }
}
