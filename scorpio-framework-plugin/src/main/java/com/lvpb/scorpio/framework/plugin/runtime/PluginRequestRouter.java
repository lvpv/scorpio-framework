package com.lvpb.scorpio.framework.plugin.runtime;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.runtime.PluginRuntimeManager.PluginInstance;
import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 插件请求路由器（38 号 Q5 三件套之三——/plugin/{pluginId}/** 分发）。
 *
 * <p><b>IN_PROCESS</b>：路径前缀命中 → 查 PluginRuntimeManager 取子上下文
 * → 子上下文的 HandlerMapping 处理（转发形态——不动态注册宿主 MVC Handler，
 * 避免与宿主冲突）。<b>PROCESS 协议位</b>（Q5 首期裁剪）：运行时为 PROCESS
 * 的插件——转发目标占位（sidecar 地址由 system 层配置注入——升级扩展能力
 * 清单第 1 项）。</p>
 *
 * <p><b>本类首期为服务门面形态</b>（resolve 方法供 system 的网关/前端
 * Controller 消费）——完整的 HandlerMapping 注册归装配层与 web 集成
 * （批 6 装配时接线；独立 DispatchServlet 形态登记为装配期决策）。</p>
 *
 * @author lvpb
 */
public class PluginRequestRouter {

    /**
     * 路由路径模式（/plugin/{pluginId}/**）
     */
    private static final Pattern ROUTE_PATTERN =
            Pattern.compile("^" + PluginConstants.ROUTE_PREFIX + "([a-z0-9-]+)(/.*)?$");

    private final PluginRuntimeManager runtimeManager;

    /**
     * 构造注入。
     *
     * @param runtimeManager 运行时管理器
     */
    public PluginRequestRouter(PluginRuntimeManager runtimeManager) {
        this.runtimeManager = runtimeManager;
    }

    /**
     * 解析路由（路径 → 插件实例+子路径）。
     *
     * @param requestPath 请求路径（如 /plugin/scorpio-demo/api/list）
     * @return 路由结果（null=非插件路径或插件未装载——调用方走正常链）
     */
    public @Nullable Route resolve(String requestPath) {
        if (ObjectUtil.isNull(requestPath) || !requestPath.startsWith(PluginConstants.ROUTE_PREFIX)) {
            return null;
        }
        Matcher matcher = ROUTE_PATTERN.matcher(requestPath);
        if (!matcher.matches()) {
            return null;
        }
        String pluginId = matcher.group(1);
        String subPath = ObjectUtil.isNull(matcher.group(2)) ? "/" : matcher.group(2);
        PluginRuntimeManager.PluginInstance instance = runtimeManager.find(pluginId);
        if (ObjectUtil.isNull(instance)) {
            return null;
        }
        // PROCESS 协议位：PROCESS 声明的插件首期不可路由（sidecar 未实现——
        // 升级扩展能力清单第 1 项；IN_PROCESS 正常分发）
        if (!"IN_PROCESS".equals(instance.descriptor().runtime())) {
            return new Route(pluginId, subPath, null, true);
        }
        return new Route(pluginId, subPath, instance, false);
    }

    /**
     * 路由结果。
     *
     * @param pluginId      插件 ID
     * @param subPath       子路径（插件内路径）
     * @param instance      IN_PROCESS 实例（PROCESS 时 null）
     * @param processMode   是否 PROCESS 形态（协议位——首期不可分发）
     */
    public record Route(String pluginId, String subPath,
                        @Nullable PluginInstance instance,
                        boolean processMode) {
    }
}
