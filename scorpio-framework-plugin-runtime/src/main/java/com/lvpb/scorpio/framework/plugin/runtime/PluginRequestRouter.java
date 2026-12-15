package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析 {@code /plugin/{pluginId}/**}。PROCESS 只标明本进程不转发。
 */
public class PluginRequestRouter {

    private static final Pattern ROUTE_PATTERN =
            Pattern.compile("^" + PluginConstants.ROUTE_PREFIX + "([a-z0-9-]+)(/.*)?$");

    private final PluginRuntimeManager runtimeManager;

    /**
     * @param runtimeManager 运行时管理器
     */
    public PluginRequestRouter(PluginRuntimeManager runtimeManager) {
        this.runtimeManager = runtimeManager;
    }

    /**
     * @param requestPath 请求路径
     * @return 路由；不是插件路径或未装载时为 null
     */
    public @Nullable Route resolve(String requestPath) {
        if (requestPath == null || !requestPath.startsWith(PluginConstants.ROUTE_PREFIX)) {
            return null;
        }
        Matcher matcher = ROUTE_PATTERN.matcher(requestPath);
        if (!matcher.matches()) {
            return null;
        }
        String pluginId = matcher.group(1);
        String subPath = matcher.group(2) == null ? "/" : matcher.group(2);
        PluginRuntimeManager.PluginInstance instance = runtimeManager.find(pluginId);
        if (instance != null) {
            if (PluginConstants.RUNTIME_PROCESS.equals(instance.descriptor().runtime())) {
                return new Route(pluginId, subPath, null, true);
            }
            return new Route(pluginId, subPath, instance, false);
        }
        var declared = runtimeManager.declared(pluginId);
        if (declared != null && PluginConstants.RUNTIME_PROCESS.equals(declared.runtime())) {
            return new Route(pluginId, subPath, null, true);
        }
        return null;
    }

    /**
     * @param pluginId    插件 ID
     * @param subPath     插件内路径
     * @param instance    IN_PROCESS 实例
     * @param processMode PROCESS 时为 true，且 instance 为空
     */
    public record Route(String pluginId, String subPath,
                        PluginRuntimeManager.@Nullable PluginInstance instance,
                        boolean processMode) {
    }
}
