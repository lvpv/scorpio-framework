package com.lvpb.scorpio.framework.plugin.runtime;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 插件运行时管理器（38 号 Q5 三件套之二——IN_PROCESS 子上下文生命周期）。
 *
 * <p><b>生命周期</b>：装载（PluginClassLoader+子上下文 componentScan 锚定
 * 插件包路径[Q2 入口约定]）→ 原子切换（升级：新上下文就绪→路由映射替换→
 * 旧上下文排空关闭——不重启主服务）→ 卸载（摘路由→destroy beans→
 * close ClassLoader→executor 一并 destroy）。</p>
 *
 * <p><b>子上下文形态</b>（评审本地实证）：parent=宿主上下文——子可见父
 * Bean（平台 API）、父看不到子 Bean（隔离成立）。插件自己的
 * Mapper/Job/Consumer/Listener 由子上下文管理不复用宿主 Bean。</p>
 *
 * <p><b>插件主包推导</b>：约定 {@code plugin.{id}} 形态（scorpio-demo →
 * plugin.scorpio-demo）——componentScan 锚点；描述无 entrypoint（Q2 纯
 * 元数据裁决），包名约定是入口的唯一来源。</p>
 *
 * @author lvpb
 */
@Slf4j
public class PluginRuntimeManager {

    private final ApplicationContext hostContext;
    private final Map<String, PluginInstance> running = new ConcurrentHashMap<>();

    /**
     * 切换宽限期（旧实例在途请求排空窗口）
     */
    private static final long SWAP_GRACE_MILLIS = 5_000;

    /**
     * 构造注入。
     *
     * @param hostContext 宿主上下文（子上下文的 parent——只暴露平台公开 API）
     */
    public PluginRuntimeManager(ApplicationContext hostContext) {
        this.hostContext = hostContext;
    }

    /**
     * 待装载清单（auto 扫描发现的描述——启动收口时装载）。
     */
    private final List<PluginDescriptor> pending = new CopyOnWriteArrayList<>();

    /**
     * 登记待装载插件（装配层 auto 扫描发现——启动收口 loadPending 统一装载，
     * 避免装配期装载破坏 Bean 生命周期的时序）。
     *
     * @param descriptor 插件描述
     */
    public void markPending(PluginDescriptor descriptor) {
        pending.add(descriptor);
    }

    /**
     * 装载全部待装载插件（启动收口调用——目录约定：{descriptorDir}/{id}.jar）。
     *
     * @param descriptorDir 插件目录（jar 文件名与插件 ID 对应的约定）
     */
    public void loadPending(String descriptorDir) {
        for (PluginDescriptor descriptor : pending) {
            Path jarPath = Path.of(descriptorDir,
                    descriptor.id() + ".jar");
            if (!java.nio.file.Files.exists(jarPath)) {
                log.warn("[scorpio][plugin] 待装载插件 jar 缺失（跳过）: {}", jarPath);
                continue;
            }
            try {
                load(descriptor, jarPath);
            } catch (Exception e) {
                log.error("[scorpio][plugin] 启动装载失败（插件停 FAILED 不影响宿主）: {} - {}",
                        descriptor.id(), e.getMessage());
            }
        }
        pending.clear();
    }

    /**
     * 装载插件（IN_PROCESS——ClassLoader+子上下文）。
     *
     * @param descriptor 插件描述
     * @param jarPath    插件 jar 路径
     * @return 装载的插件实例（已注册进路由表）
     * @throws BusinessException PLUGIN_RUNTIME_ERROR（装载失败——该插件 FAILED 不影响其他）
     */
    public PluginInstance load(PluginDescriptor descriptor, Path jarPath) {
        PluginClassLoader classLoader = null;
        AnnotationConfigApplicationContext childContext = null;
        try {
            classLoader = new PluginClassLoader(jarPath,
                    hostContext.getClassLoader());
            childContext = new AnnotationConfigApplicationContext();
            childContext.setParent(hostContext);
            childContext.setClassLoader(classLoader);
            String basePackage = "plugin." + descriptor.id();
            childContext.scan(basePackage);
            childContext.refresh();
            PluginInstance instance = new PluginInstance(descriptor, classLoader, childContext);
            running.put(descriptor.id(), instance);
            log.info("[scorpio][plugin] 插件已装载: {} v{} ({} beans)",
                    descriptor.id(), descriptor.version(),
                    childContext.getBeanDefinitionCount());
            return instance;
        } catch (Exception e) {
            // 失败路径兑底回收（P0-3 修复）：已创建的子上下文与 ClassLoader 先关再抛——
            // 否则每次装载失败确定性泄漏一个 ClassLoader 及其 jar 句柄（反复重试线性累积）
            if (ObjectUtil.isNotNull(childContext)) {
                try {
                    childContext.close();
                } catch (Exception closeFailure) {
                    log.warn("[scorpio][plugin] 失败装载的子上下文关闭异常（忽略继续回收）: {}",
                            closeFailure.getMessage());
                }
            }
            if (ObjectUtil.isNotNull(classLoader)) {
                try {
                    classLoader.close();
                } catch (IOException closeFailure) {
                    log.warn("[scorpio][plugin] 失败装载的 ClassLoader 关闭异常（忽略）: {}",
                            closeFailure.getMessage());
                }
            }
            throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR,
                    "插件装载失败: " + descriptor.id() + " - " + e.getMessage());
        }
    }

    /**
     * 升级原子切换（新实例就绪→路由映射替换→旧实例关闭——秒级窗口）。
     *
     * @param newInstance 新装载的实例（load 的返回值）
     */
    public void swap(PluginInstance newInstance) {
        PluginInstance old = running.put(newInstance.descriptor().id(), newInstance);
        if (ObjectUtil.isNotNull(old)) {
            log.info("[scorpio][plugin] 插件原子切换: {} v{} → v{}（旧上下文宽限 {}ms 后关闭）",
                    newInstance.descriptor().id(), old.descriptor().version(),
                    newInstance.descriptor().version(), SWAP_GRACE_MILLIS);
            // P1-21 修复：宽限期延迟关闭——此前 put 替换路由后立即 old.shutdown()
            // （context.close() destroy 全部插件 Bean），已拿到旧实例的在途请求
            // 将命中已销毁依赖（注入字段失效/数据源关闭）。宽限窗口让在途请求
            // 自然完成，秒级延迟换取切换零踩踏（升级是管理操作低频，可接受）。
            Thread graceCloser = new Thread(() -> {
                try {
                    Thread.sleep(SWAP_GRACE_MILLIS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                old.shutdown();
            }, "scorpio-plugin-swap-grace");
            graceCloser.setDaemon(true);
            graceCloser.start();
        }
    }

    /**
     * 卸载插件（摘表→destroy→close）。
     *
     * @param pluginId 插件 ID
     */
    public void unload(String pluginId) {
        PluginInstance instance = running.remove(pluginId);
        if (ObjectUtil.isNotNull(instance)) {
            instance.shutdown();
            log.info("[scorpio][plugin] 插件已卸载: {}", pluginId);
        }
    }

    /**
     * 按插件 ID 取运行实例（路由器用）。
     *
     * @param pluginId 插件 ID
     * @return 实例（null=未装载）
     */
    public @Nullable PluginInstance find(String pluginId) {
        return running.get(pluginId);
    }

    /**
     * 运行中的插件数（自知）。
     *
     * @return 数量
     */
    public int size() {
        return running.size();
    }

    /**
     * 全部关闭（停机链——P0-4 修复：经装配层 @Bean(destroyMethod="shutdownAll")
     * 挂入 Spring 停机链；此前无任何接线，宿主关闭时全部插件子上下文与
     * ClassLoader 不回收）。
     */
    public void shutdownAll() {
        running.values().forEach(PluginInstance::shutdown);
        running.clear();
        log.info("[scorpio][plugin] 停机链执行完成——全部插件子上下文与 ClassLoader 已回收");
    }

    /**
     * 运行中插件实例（描述+ClassLoader+子上下文的三元绑定）。
     *
     * @param descriptor 描述
     * @param classLoader 类加载器
     * @param context     子上下文
     */
    public record PluginInstance(PluginDescriptor descriptor,
                                 PluginClassLoader classLoader,
                                 AnnotationConfigApplicationContext context) {

        /**
         * 关闭（destroy beans→close ClassLoader——executor 随子上下文 destroy）。
         */
        public void shutdown() {
            context.close();
            try {
                classLoader.close();
            } catch (Exception e) {
                // 泄漏诚实声明：尽力清理——第三方静态缓存可能持引用
                // （Q5 裁剪点登记第 3 项：根治走 PROCESS 通道）
            }
        }
    }
}
