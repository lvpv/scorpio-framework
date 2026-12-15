package com.lvpb.scorpio.framework.plugin.descriptor;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 描述文件只接受严格 JSON。重复字段、未知字段、超限、数字强转和尾部垃圾都失败。
 */
class PluginDescriptorContractTest {

    @Test
    void readsMinimalDescriptor() {
        PluginDescriptor descriptor = PluginDescriptorReader.read(legal());
        assertThat(descriptor.id()).isEqualTo("demo");
        assertThat(descriptor.features()).isEmpty();
        assertThat(descriptor.requiresPlugins()).isEmpty();
        PluginDescriptorValidator.validate(descriptor);
    }

    @Test
    void rejectsDuplicateFields() {
        assertInvalid(legal().replace("\"id\":\"demo\"", "\"id\":\"demo\",\"id\":\"other\""));
    }

    @Test
    void rejectsUnknownFields() {
        assertInvalid(legal().replace("\"publisher\":\"scorpio\"", "\"publisher\":\"scorpio\",\"extra\":true"));
    }

    @Test
    void rejectsDescriptorOver64KiB() {
        String huge = "{\"id\":\"" + "a".repeat(70_000) + "\"}";
        assertThat(huge.getBytes(java.nio.charset.StandardCharsets.UTF_8).length)
                .isGreaterThan(64 * 1024);
        assertInvalid(huge);
    }

    @Test
    void rejectsNumericCoercionIntoString() {
        assertInvalid(legal().replace("\"id\":\"demo\"", "\"id\":1"));
    }

    @Test
    void rejectsTrailingTokens() {
        assertInvalid(legal() + " {}");
    }

    private static void assertInvalid(String json) {
        assertThatThrownBy(() -> PluginDescriptorReader.read(json))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_INVALID);
    }

    private static String legal() {
        return "{\"id\":\"demo\",\"name\":\"Demo\",\"version\":\"1.0.0\",\"edition\":\"community\","
                + "\"requiresCore\":\">=1.0.0\",\"runtime\":\"IN_PROCESS\",\"publisher\":\"scorpio\"}";
    }
}
