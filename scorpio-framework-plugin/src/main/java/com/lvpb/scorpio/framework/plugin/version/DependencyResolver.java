package com.lvpb.scorpio.framework.plugin.version;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 依赖解析器（38 号 Q2 版本层——依赖图构建/循环检测/冲突检查/兼容性报告）。
 *
 * <p><b>安装期检查</b>（需插件全集——与读取期单文件校验分层）：
 * 传递依赖闭包解析+循环检测（DFS 三色标记）+冲突检测+核心版本兼容。
 * 全过则输出拓扑序（安装顺序——被依赖者在前）。</p>
 *
 * @author lvpb
 */
public final class DependencyResolver {

    private DependencyResolver() {
    }

    /**
     * 解析插件全集（安装预检——依赖/冲突/兼容全检查）。
     *
     * @param coreVersion 当前核心版本
     * @param descriptors 待安装的插件描述集
     * @return 拓扑序安装清单（被依赖者在前）
     * @throws BusinessException PLUGIN_CORE_INCOMPATIBLE / PLUGIN_DEPENDENCY_INVALID / PLUGIN_CONFLICT
     */
    public static List<PluginDescriptor> resolve(String coreVersion, List<PluginDescriptor> descriptors) {
        Map<String, PluginDescriptor> byId = new HashMap<>();
        for (PluginDescriptor descriptor : descriptors) {
            if (ObjectUtil.isNotNull(byId.putIfAbsent(descriptor.id(), descriptor))) {
                throw dependency("插件 ID 重复: " + descriptor.id());
            }
        }
        // 核心版本兼容
        SemVer core = SemVer.parse(coreVersion);
        for (PluginDescriptor descriptor : descriptors) {
            VersionRange range = VersionRange.parse(descriptor.requiresCore());
            if (!range.matches(core)) {
                throw new BusinessException(CoreExceptionCode.BUSINESS_ERROR,
                        "插件 " + descriptor.id() + " 要求核心 " + descriptor.requiresCore()
                                + "，当前 " + coreVersion, null);
            }
        }
        // 冲突检测（两两——conflicts 声明命中全集内其他插件即冲突）
        for (PluginDescriptor descriptor : descriptors) {
            for (String conflict : descriptor.conflicts()) {
                if (byId.containsKey(conflict)) {
                    throw new BusinessException(CoreExceptionCode.RESOURCE_CONFLICT,
                            "插件 " + descriptor.id() + " 与 " + conflict + " 冲突", null);
                }
            }
        }
        // 依赖闭包+循环检测（DFS 三色：0=white 1=gray 2=black——gray→gray 即环）
        Map<String, Integer> color = new HashMap<>();
        List<PluginDescriptor> topo = new ArrayList<>();
        for (PluginDescriptor descriptor : descriptors) {
            if (color.getOrDefault(descriptor.id(), 0) == 0) {
                visit(descriptor, byId, color, topo);
            }
        }
        return topo;
    }

    private static void visit(PluginDescriptor descriptor, Map<String, PluginDescriptor> byId,
                              Map<String, Integer> color, List<PluginDescriptor> topo) {
        color.put(descriptor.id(), 1);
        for (String required : descriptor.requiresPlugins()) {
            PluginDescriptor dependency = byId.get(required);
            if (ObjectUtil.isNull(dependency)) {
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

    private static BusinessException dependency(String message) {
        return new BusinessException(CoreExceptionCode.BUSINESS_ERROR, message, null);
    }
}
