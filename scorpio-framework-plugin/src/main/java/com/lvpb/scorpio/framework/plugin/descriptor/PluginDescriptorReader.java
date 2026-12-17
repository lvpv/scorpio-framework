package com.lvpb.scorpio.framework.plugin.descriptor;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.springframework.util.StringUtils;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * 插件描述读取。只服务描述文件的严格 {@link JsonMapper}：未知字段、重复字段、尾部垃圾、数字强转字符串都在这一层失败。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PluginDescriptorReader {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> {
                config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
                config.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
                config.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
            })
            .build();

    private PluginDescriptorReader() {
    }

    /**
     * @param json 描述原文
     * @return 描述
     */
    public static PluginDescriptor read(String json) {
        if (!StringUtils.hasText(json)) {
            throw invalid("描述文件为空");
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > PluginConstants.DESCRIPTOR_MAX_BYTES) {
            throw invalid("描述文件超过 " + (PluginConstants.DESCRIPTOR_MAX_BYTES / 1024) + " KiB 上限");
        }
        PluginDescriptor descriptor;
        try {
            descriptor = MAPPER.readValue(json, PluginDescriptor.class);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw invalid("JSON 解析失败: " + ex.getMessage(), ex);
        }
        if (Objects.isNull(descriptor)) {
            throw invalid("描述内容为 null");
        }
        requireText(descriptor.id(), "id");
        requireText(descriptor.name(), "name");
        requireText(descriptor.version(), "version");
        requireText(descriptor.edition(), "edition");
        requireText(descriptor.requiresCore(), "requiresCore");
        requireText(descriptor.runtime(), "runtime");
        requireText(descriptor.publisher(), "publisher");
        return descriptor;
    }

    private static void requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw invalid("缺少必填字段: " + field);
        }
    }

    private static FrameworkException invalid(String message) {
        return new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_INVALID, message);
    }

    private static FrameworkException invalid(String message, Throwable cause) {
        return new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_INVALID, message, cause);
    }
}
