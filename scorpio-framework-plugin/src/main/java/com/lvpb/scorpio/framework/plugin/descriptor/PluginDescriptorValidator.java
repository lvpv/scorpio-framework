package com.lvpb.scorpio.framework.plugin.descriptor;

import com.lvpb.scorpio.framework.plugin.version.VersionRange;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.version.SemVer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 插件描述校验器（38 号 Q2——层 3 语义防线）。
 *
 * <p>读取期单文件可判的格式规则全在此（报错早定位准）；依赖/冲突等需要
 * 插件全集的检查归版本层（DependencyResolver）。校验规则：</p>
 * <ul>
 *   <li>ID：{@code [a-z0-9-] 3~64}；name 1~128</li>
 *   <li>version：SemVer 严格解析</li>
 *   <li>edition：community | enterprise</li>
 *   <li>requiresCore：AND 比较式（VersionRange 解析）</li>
 *   <li>features：{@code [a-z0-9.-]} 每段 1~64、ee. 与 edition 匹配
 *       （enterprise 才能声明 ee. 功能——community 插件声明 ee. 是配置矛盾）</li>
 *   <li>依赖/冲突不自引用</li>
 *   <li>migrations.location 锚定 {@code db/plugin/{id}/}</li>
 *   <li>runtime：IN_PROCESS | PROCESS</li>
 * </ul>
 *
 * @author lvpb
 */
public final class PluginDescriptorValidator {

    /**
     * ID 命名规范
     */
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9-]{3,64}$");

    /**
     * feature 码规范
     */
    private static final Pattern FEATURE_PATTERN = Pattern.compile("^[a-z0-9.-]{1,64}$");

    private PluginDescriptorValidator() {
    }

    /**
     * 校验描述（层 3 语义规则——全过则合法）。
     *
     * @param descriptor 描述
     * @throws BusinessException PLUGIN_DESCRIPTOR_VALIDATION_FAILED（首条违规）
     */
    public static void validate(PluginDescriptor descriptor) {
        // ID 与 name
        if (!ID_PATTERN.matcher(descriptor.id()).matches()) {
            throw validation("id 须为 [a-z0-9-] 3~64: " + descriptor.id());
        }
        if (ObjectUtil.isNull(descriptor.name()) || descriptor.name().isBlank()
                || descriptor.name().length() > 128) {
            throw validation("name 须 1~128 字符");
        }
        // version：SemVer
        if (!SemVer.isValid(descriptor.version())) {
            throw validation("version 须合法 SemVer: " + descriptor.version());
        }
        // edition
        if (!"community".equals(descriptor.edition()) && !"enterprise".equals(descriptor.edition())) {
            throw validation("edition 须 community 或 enterprise: " + descriptor.edition());
        }
        // requiresCore：AND 比较式
        try {
            VersionRange.parse(descriptor.requiresCore());
        } catch (Exception e) {
            throw validation("requiresCore 须合法 AND 比较式: " + descriptor.requiresCore());
        }
        // features 规范 + ee. 与 edition 匹配
        for (String feature : descriptor.features()) {
            if (!FEATURE_PATTERN.matcher(feature).matches()) {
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
        // 依赖/冲突不自引用
        requireNoSelfReference(descriptor.id(), descriptor.requiresPlugins(), "requiresPlugins");
        requireNoSelfReference(descriptor.id(), descriptor.conflicts(), "conflicts");
        // 迁移路径锚定
        if (ObjectUtil.isNotNull(descriptor.migrations())) {
            String location = descriptor.migrations().location();
            String anchor = PluginConstants.MIGRATION_PATH_PREFIX + descriptor.id() + "/";
            if (ObjectUtil.isNull(location) || !location.equals(anchor) && !location.startsWith(anchor)) {
                throw validation("migrations.location 须锚定 " + anchor);
            }
        }
        // runtime
        if (!PluginConstants.RUNTIME_IN_PROCESS.equals(descriptor.runtime())
                && !PluginConstants.RUNTIME_PROCESS.equals(descriptor.runtime())) {
            throw validation("runtime 须 IN_PROCESS 或 PROCESS: " + descriptor.runtime());
        }
        // publisher
        if (ObjectUtil.isNull(descriptor.publisher()) || descriptor.publisher().isBlank()) {
            throw validation("publisher 不能为空");
        }
    }

    private static void requireNoSelfReference(String id, List<String> others, String field) {
        if (ObjectUtil.isNotNull(others) && others.contains(id)) {
            throw validation(field + " 不能自引用: " + id);
        }
    }

    private static BusinessException validation(String message) {
        return new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, message, null);
    }
}
