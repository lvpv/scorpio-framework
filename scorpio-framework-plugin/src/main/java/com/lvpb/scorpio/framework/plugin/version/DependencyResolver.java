package com.lvpb.scorpio.framework.plugin.version;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 依赖图。拓扑序把被依赖者放在前面。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class DependencyResolver {

    private DependencyResolver() {
    }

    /**
     * @param coreVersion 当前核心版本
     * @param descriptors 插件全集
     * @return 安装顺序
     */
    public static List<PluginDescriptor> resolve(String coreVersion, List<PluginDescriptor> descriptors) {
        Map<String, PluginDescriptor> byId = new HashMap<>();
        for (PluginDescriptor descriptor : descriptors) {
            if (Objects.nonNull(byId.putIfAbsent(descriptor.id(), descriptor))) {
                throw dependency("插件 ID 重复: " + descriptor.id());
            }
        }
        SemVer core = SemVer.parse(coreVersion);
        for (PluginDescriptor descriptor : descriptors) {
            VersionRange range = VersionRange.parse(descriptor.requiresCore());
            if (!range.matches(core)) {
                throw new FrameworkException(PluginReason.PLUGIN_CORE_INCOMPATIBLE,
                        "插件 " + descriptor.id() + " 要求核心 " + descriptor.requiresCore() + "，当前 " + coreVersion);
            }
        }
        for (PluginDescriptor descriptor : descriptors) {
            for (String conflict : descriptor.conflicts()) {
                if (byId.containsKey(conflict)) {
                    throw new FrameworkException(PluginReason.PLUGIN_CONFLICT,
                            "插件 " + descriptor.id() + " 与 " + conflict + " 冲突");
                }
            }
        }
        Map<String, Integer> color = new HashMap<>();
        List<PluginDescriptor> topo = new ArrayList<>();
        for (PluginDescriptor descriptor : descriptors) {
            if (color.getOrDefault(descriptor.id(), 0) == 0) {
                visit(descriptor, byId, color, topo);
            }
        }
        return List.copyOf(topo);
    }

    private static void visit(PluginDescriptor descriptor, Map<String, PluginDescriptor> byId,
                              Map<String, Integer> color, List<PluginDescriptor> topo) {
        color.put(descriptor.id(), 1);
        for (String required : descriptor.requiresPlugins()) {
            PluginDescriptor dependency = byId.get(required);
            if (Objects.isNull(dependency)) {
                throw dependency("插件 " + descriptor.id() + " 依赖缺失: " + required);
            }
            int depColor = color.getOrDefault(required, 0);
            if (depColor == 1) {
                throw dependency("依赖循环: " + descriptor.id() + " → " + required);
            }
            if (depColor == 0) {
                visit(dependency, byId, color, topo);
            }
        }
        color.put(descriptor.id(), 2);
        topo.add(descriptor);
    }

    private static FrameworkException dependency(String message) {
        return new FrameworkException(PluginReason.PLUGIN_DEPENDENCY_INVALID, message);
    }
}
