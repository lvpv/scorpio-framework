package com.lvpb.scorpio.example.genericplugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorReader;
import com.lvpb.scorpio.framework.plugin.version.SemVer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 plugin：SemVer + 描述严格读取。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericPluginIT {

    /** SemVer 解析 */
    @Test
    void semVerParsesStrictTriplets() {
        assertThat(SemVer.parse("1.2.3").major()).isEqualTo(1);
        assertThat(SemVer.isValid("1.2")).isFalse();
    }

    /** 合法描述可读；非法字段拒 */
    @Test
    void descriptorReaderAcceptsMinimalAndRejectsUnknown() {
        String json = """
                {
                  "id": "demo-plugin",
                  "name": "Demo",
                  "version": "1.0.0",
                  "edition": "community",
                  "requiresCore": ">=1.0.0",
                  "runtime": "IN_PROCESS",
                  "publisher": "lvpb"
                }
                """;
        PluginDescriptor descriptor = PluginDescriptorReader.read(json);
        assertThat(descriptor.id()).isEqualTo("demo-plugin");
        assertThat(descriptor.version()).isEqualTo("1.0.0");

        assertThatThrownBy(() -> PluginDescriptorReader.read(
                """
                {"id":"x","name":"x","version":"1.0.0","edition":"community","requiresCore":">=1.0.0","runtime":"IN_PROCESS","publisher":"lvpb","unknown":1}
                """))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(CoreExceptionCode.INVALID_PARAM.code());
    }
}
