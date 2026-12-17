package com.lvpb.scorpio.framework.core.util;

import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.ServerException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * JSON 单点工具（Jackson 3）。中性序列化，<b>不做</b> JS 安全 Long 改写
 * （大数策略仅 HTTP 通道，见 web {@code BigNumberSerializer}）。
 * 失败抛 {@link ServerException}，不进业务码通道。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JsonUtils {

    /** 中性 ObjectMapper 单例（统一时间格式；无 JS 安全 Long 改写） */
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .addModule(buildCoreModule())
            .build();

    private static SimpleModule buildCoreModule() {
        SimpleModule module = new SimpleModule("scorpio-core-json");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(CommonConstants.DATE_TIME_PATTERN);
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return module;
    }

    /**
     * 序列化为 JSON。失败抛 {@link ServerException}。
     *
     * @param obj 对象，可为 null
     * @return JSON 文本
     */
    public static String toJson(@Nullable Object obj) {
        try {
            return OBJECT_MAPPER.writeValueAsString(obj);
        } catch (JacksonException ex) {
            throw new ServerException(CoreExceptionCode.INTERNAL_ERROR, "JSON 序列化失败", ex);
        }
    }

    /**
     * 按类型反序列化。空白或 JSON {@code null} 返回 null。
     *
     * @param json JSON 文本，可为 null
     * @param type 目标类型
     * @param <T>  目标类型
     * @return 对象；空白输入为 null
     */
    public static <T> @Nullable T fromJson(@Nullable String json, @NonNull Class<T> type) {
        if (Objects.isNull(json) || json.isBlank() || "null".equals(json.trim())) {
            return null;
        }
        return readValue(json, OBJECT_MAPPER.constructType(type));
    }

    /**
     * 按泛型反序列化。空白或 JSON {@code null} 返回 null。
     *
     * @param json    JSON 文本，可为 null
     * @param typeRef 目标泛型
     * @param <T>     目标类型
     * @return 对象；空白输入为 null
     */
    public static <T> @Nullable T fromJson(@Nullable String json, @NonNull TypeReference<T> typeRef) {
        if (Objects.isNull(json) || json.isBlank() || "null".equals(json.trim())) {
            return null;
        }
        return readValue(json, OBJECT_MAPPER.constructType(typeRef));
    }

    private static <T> T readValue(@NonNull String json, @NonNull JavaType type) {
        try {
            return OBJECT_MAPPER.readValue(json, type);
        } catch (JacksonException ex) {
            throw new ServerException(CoreExceptionCode.INTERNAL_ERROR,
                    "JSON 反序列化失败: " + ex.getOriginalMessage(), ex);
        }
    }

    /**
     * 反序列化为 Map。空白或 JSON {@code null} 返回空 Map。
     *
     * @param json JSON 文本，可为 null
     * @return 保持键顺序的 Map，不为 null
     */
    public static Map<String, Object> toMap(@Nullable String json) {
        if (Objects.isNull(json) || json.isBlank() || "null".equals(json.trim())) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> map = OBJECT_MAPPER.readValue(json,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            return Objects.isNull(map) ? new LinkedHashMap<>() : map;
        } catch (JacksonException ex) {
            throw new ServerException(CoreExceptionCode.INTERNAL_ERROR,
                    "JSON 转换 Map 失败: " + ex.getOriginalMessage(), ex);
        }
    }
}
