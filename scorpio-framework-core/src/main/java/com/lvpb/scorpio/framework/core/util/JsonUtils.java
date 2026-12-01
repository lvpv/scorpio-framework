package com.lvpb.scorpio.framework.core.util;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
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

/**
 * JSON 单点工具（Jackson 3）。失败抛 {@link ServerException}，不进业务码通道。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JsonUtils {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .addModule(buildCoreModule())
            .build();

    private static SimpleModule buildCoreModule() {
        SimpleModule module = new SimpleModule("scorpio-core-json");
        module.addSerializer(Long.class, BigNumberSerializer.INSTANCE);
        module.addSerializer(Long.TYPE, BigNumberSerializer.INSTANCE);
        module.addSerializer(java.math.BigInteger.class, BigNumberSerializer.INSTANCE);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(CommonConstants.DATE_TIME_PATTERN);
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return module;
    }

    public static String toJson(@Nullable Object obj) {
        try {
            return OBJECT_MAPPER.writeValueAsString(obj);
        } catch (JacksonException ex) {
            throw new ServerException(CoreExceptionCode.INTERNAL_ERROR, "JSON 序列化失败", ex);
        }
    }

    public static <T> @Nullable T fromJson(@Nullable String json, @NonNull Class<T> type) {
        if (StrUtil.isBlank(json) || "null".equals(StrUtil.trim(json))) {
            return null;
        }
        return readValue(json, OBJECT_MAPPER.constructType(type));
    }

    public static <T> @Nullable T fromJson(@Nullable String json, @NonNull TypeReference<T> typeRef) {
        if (StrUtil.isBlank(json) || "null".equals(StrUtil.trim(json))) {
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

    public static Map<String, Object> toMap(@Nullable String json) {
        if (StrUtil.isBlank(json) || "null".equals(StrUtil.trim(json))) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> map = OBJECT_MAPPER.readValue(json,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            return ObjectUtil.isNull(map) ? new LinkedHashMap<>() : map;
        } catch (JacksonException ex) {
            throw new ServerException(CoreExceptionCode.INTERNAL_ERROR,
                    "JSON 转换 Map 失败: " + ex.getOriginalMessage(), ex);
        }
    }
}
