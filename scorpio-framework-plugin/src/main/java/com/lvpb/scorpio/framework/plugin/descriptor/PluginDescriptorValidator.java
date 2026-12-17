package com.lvpb.scorpio.framework.plugin.descriptor;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import com.lvpb.scorpio.framework.plugin.version.SemVer;
import com.lvpb.scorpio.framework.plugin.version.VersionRange;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * 描述语义校验。依赖闭包、冲突与核心版本比对在 {@code DependencyResolver}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PluginDescriptorValidator {

    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9-]{3,64}$");
    private static final Pattern FEATURE_PATTERN = Pattern.compile("^[a-z0-9.-]{1,64}$");
    private static final Pattern SIGNATURE_PATTERN = Pattern.compile("^ed25519:[A-Za-z0-9._-]+:[A-Za-z0-9+/=]+$");

    private PluginDescriptorValidator() {
    }

    /**
     * @param descriptor 描述
     */
    public static void validate(PluginDescriptor descriptor) {
        if (Objects.isNull(descriptor)) {
            throw validation("描述为空");
        }
        if (Objects.isNull(descriptor.id()) || !ID_PATTERN.matcher(descriptor.id()).matches()) {
            throw validation("id 须为 [a-z0-9-] 3~64: " + descriptor.id());
        }
        if (!StringUtils.hasText(descriptor.name()) || descriptor.name().length() > 128) {
            throw validation("name 须 1~128 字符");
        }
        if (!SemVer.isValid(descriptor.version())) {
            throw validation("version 须合法 SemVer: " + descriptor.version());
        }
        if (!"community".equals(descriptor.edition()) && !"enterprise".equals(descriptor.edition())) {
            throw validation("edition 须 community 或 enterprise: " + descriptor.edition());
        }
        try {
            VersionRange.parse(descriptor.requiresCore());
        } catch (FrameworkException ex) {
            throw validation("requiresCore 须合法 AND 比较式: " + descriptor.requiresCore());
        }
        for (String feature : descriptor.features()) {
            if (Objects.isNull(feature) || !FEATURE_PATTERN.matcher(feature).matches()) {
                throw validation("feature 码须 [a-z0-9.-] 1~64: " + feature);
            }
            if (feature.startsWith(PluginConstants.ENTERPRISE_FEATURE_PREFIX)
                    && !"enterprise".equals(descriptor.edition())) {
                throw validation("community 插件不能声明 ee. 功能: " + feature);
            }
        }
        Set<String> featureSet = new HashSet<>(descriptor.features());
        if (featureSet.size() != descriptor.features().size()) {
            throw validation("features 存在重复");
        }
        requireIds(descriptor.id(), descriptor.requiresPlugins(), "requiresPlugins");
        requireIds(descriptor.id(), descriptor.conflicts(), "conflicts");
        if (Objects.nonNull(descriptor.migrations())) {
            String location = descriptor.migrations().location();
            String anchor = PluginConstants.MIGRATION_PATH_PREFIX + descriptor.id() + "/";
            if (Objects.isNull(location) || (!location.equals(anchor) && !location.startsWith(anchor))) {
                throw validation("migrations.location 须锚定 " + anchor);
            }
        }
        if (Objects.nonNull(descriptor.server())) {
            String basePackage = descriptor.server().basePackage();
            if (StringUtils.hasText(basePackage) && !PluginBasePackage.isLegal(basePackage)) {
                throw validation("server.basePackage 不是合法 Java 包: " + basePackage);
            }
        }
        if (!PluginConstants.RUNTIME_IN_PROCESS.equals(descriptor.runtime())
                && !PluginConstants.RUNTIME_PROCESS.equals(descriptor.runtime())) {
            throw validation("runtime 须 IN_PROCESS 或 PROCESS: " + descriptor.runtime());
        }
        if (!StringUtils.hasText(descriptor.publisher())) {
            throw validation("publisher 不能为空");
        }
        if (StringUtils.hasText(descriptor.signature())
                && !SIGNATURE_PATTERN.matcher(descriptor.signature()).matches()) {
            throw validation("signature 须为 ed25519:<keyId>:<signatureBase64>");
        }
    }

    private static void requireIds(String id, List<String> others, String field) {
        for (String other : others) {
            if (Objects.isNull(other) || !ID_PATTERN.matcher(other).matches()) {
                throw validation(field + " 含非法 id: " + other);
            }
            if (other.equals(id)) {
                throw validation(field + " 不能自引用: " + id);
            }
        }
    }

    private static FrameworkException validation(String message) {
        return new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED, message);
    }
}
