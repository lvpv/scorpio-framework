package com.lvpb.scorpio.framework.plugin.runtime;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.delivery.PackageSignatureVerifier;
import com.lvpb.scorpio.framework.plugin.delivery.PluginZipReader;
import com.lvpb.scorpio.framework.plugin.delivery.ZipStructure;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginBasePackage;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorValidator;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * IN_PROCESS 宿主。{@code prepare} 不进入当前映射；健康检查通过后才原子替换。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@Slf4j
public class PluginRuntimeManager {

    private final ApplicationContext hostContext;
    private final PluginApiCatalog catalog;
    private final PackageSignatureVerifier verifier;
    private final Map<String, String> trustedKeys;
    private final ScorpioPluginProperties.PackageLimits limits;
    private final Duration healthTimeout;
    private final Duration swapGrace;
    private final Map<String, PluginInstance> running = new ConcurrentHashMap<>();
    private final Map<String, PluginDescriptor> processOnly = new ConcurrentHashMap<>();
    private final ScheduledExecutorService graceExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "scorpio-plugin-swap-grace");
        thread.setDaemon(true);
        return thread;
    });
    private final CopyOnWriteArraySet<ScheduledFuture<?>> graceTasks = new CopyOnWriteArraySet<>();

    /**
     * @param hostContext   宿主，只用来按白名单抄 Bean
     * @param catalog       可注入类型
     * @param verifier      包签名
     * @param trustedKeys   信任公钥
     * @param limits        ZIP 限额
     * @param healthTimeout 健康检查超时
     * @param swapGrace     旧实例关闭宽限
     */
    public PluginRuntimeManager(ApplicationContext hostContext, PluginApiCatalog catalog,
                                PackageSignatureVerifier verifier, Map<String, String> trustedKeys,
                                ScorpioPluginProperties.PackageLimits limits, Duration healthTimeout,
                                Duration swapGrace) {
        this.hostContext = hostContext;
        this.catalog = Objects.isNull(catalog) ? PluginApiCatalog.none() : catalog;
        this.verifier = Objects.isNull(verifier) ? PackageSignatureVerifier.ED25519 : verifier;
        this.trustedKeys = Objects.isNull(trustedKeys) ? Map.of() : Map.copyOf(trustedKeys);
        this.limits = limits;
        this.healthTimeout = Objects.isNull(healthTimeout) ? Duration.ofSeconds(30) : healthTimeout;
        this.swapGrace = Objects.isNull(swapGrace) ? Duration.ofSeconds(5) : swapGrace;
    }

    /**
     * 构建隔离实例，不放入当前映射。签名失败时不创建 ClassLoader。
     *
     * @param descriptor 描述
     * @param jarPath    插件 jar
     * @return 尚未激活的实例
     */
    public PluginInstance prepare(PluginDescriptor descriptor, Path jarPath) {
        PluginDescriptorValidator.validate(descriptor);
        if (PluginConstants.RUNTIME_PROCESS.equals(descriptor.runtime())) {
            throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR,
                    "PROCESS 插件不创建进程内实例: " + descriptor.id());
        }
        String basePackage = PluginBasePackage.resolve(descriptor);
        byte[] bytes = readJar(jarPath);
        ZipStructure structure = PluginZipReader.read(bytes, limits);
        if (!verifier.verify(structure, bytes, descriptor.signature(), trustedKeys)) {
            throw new FrameworkException(PluginReason.PLUGIN_SIGNATURE_REJECTED,
                    "插件包签名被拒绝: " + descriptor.id());
        }
        PluginClassLoader classLoader = null;
        AnnotationConfigApplicationContext child = null;
        try {
            classLoader = new PluginClassLoader(jarPath, hostContext.getClassLoader());
            child = new AnnotationConfigApplicationContext();
            child.setClassLoader(classLoader);
            child.getBeanFactory().setBeanClassLoader(classLoader);
            child.getDefaultListableBeanFactory().setParentBeanFactory(PluginParentBeans.filter(hostContext, catalog));
            if (registerComponents(child, classLoader, structure, basePackage) == 0) {
                throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR, "空扫描不进入运行: " + descriptor.id());
            }
            child.refresh();
            return new PluginInstance(descriptor, basePackage, classLoader, child);
        } catch (FrameworkException ex) {
            closeQuietly(child, classLoader);
            throw ex;
        } catch (Exception ex) {
            closeQuietly(child, classLoader);
            throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR,
                    "插件装载失败: " + descriptor.id() + " - " + ex.getMessage(), ex);
        }
    }

    /**
     * 健康检查通过后才替换当前映射。失败时不改旧实例，调用方负责关闭新实例。
     *
     * @param instance {@link #prepare} 的结果
     */
    public void activate(PluginInstance instance) {
        if (!healthy(instance)) {
            throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR,
                    "健康检查失败: " + instance.descriptor().id());
        }
        PluginInstance previous = running.put(instance.descriptor().id(), instance);
        if (Objects.nonNull(previous) && previous != instance) {
            scheduleClose(previous);
        }
        log.info("[scorpio][plugin] 插件进入运行: {} v{}", instance.descriptor().id(), instance.descriptor().version());
    }

    /**
     * 发现后的唯一装载入口。PROCESS 只登记、不创建实例。
     *
     * @param descriptor 描述
     * @param jarPath    插件 jar
     * @return IN_PROCESS 实例；PROCESS 为 null
     */
    public @Nullable PluginInstance install(PluginDescriptor descriptor, Path jarPath) {
        PluginDescriptorValidator.validate(descriptor);
        if (PluginConstants.RUNTIME_PROCESS.equals(descriptor.runtime())) {
            processOnly.put(descriptor.id(), descriptor);
            log.info("[scorpio][plugin] PROCESS 插件只登记、不转发: {}", descriptor.id());
            return null;
        }
        PluginInstance created = prepare(descriptor, jarPath);
        try {
            activate(created);
            return created;
        } catch (RuntimeException ex) {
            created.shutdown();
            throw ex;
        }
    }

    /**
     * @param pluginId 插件 ID
     * @return 运行中的实例
     */
    public @Nullable PluginInstance find(String pluginId) {
        return running.get(pluginId);
    }

    /**
     * @param pluginId 插件 ID
     * @return 仅登记的 PROCESS 描述
     */
    public @Nullable PluginDescriptor declared(String pluginId) {
        return processOnly.get(pluginId);
    }

    /**
     * @return 运行中的插件数。空扫描和失败装载不计入
     */
    public int size() {
        return running.size();
    }

    /**
     * 关闭全部实例并取消宽限任务。
     */
    public void shutdownAll() {
        graceTasks.forEach(task -> task.cancel(false));
        graceTasks.clear();
        graceExecutor.shutdownNow();
        List<PluginInstance> instances = List.copyOf(running.values());
        running.clear();
        processOnly.clear();
        instances.forEach(PluginInstance::shutdown);
    }

    private boolean healthy(PluginInstance instance) {
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "scorpio-plugin-health");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<Boolean> future = executor.submit(() -> indicatorsHealthy(instance));
            long timeout = Math.max(1L, healthTimeout.toMillis());
            return Boolean.TRUE.equals(future.get(timeout, TimeUnit.MILLISECONDS));
        } catch (TimeoutException ex) {
            return false;
        } catch (Exception ex) {
            return false;
        } finally {
            executor.shutdownNow();
        }
    }

    private static boolean indicatorsHealthy(PluginInstance instance) {
        Map<String, PluginHealthIndicator> indicators = instance.context().getBeansOfType(PluginHealthIndicator.class);
        for (PluginHealthIndicator indicator : indicators.values()) {
            if (!indicator.healthy()) {
                return false;
            }
        }
        return instance.context().isActive();
    }

    private void scheduleClose(PluginInstance previous) {
        long delay = Math.max(0L, swapGrace.toMillis());
        ScheduledFuture<?> future = graceExecutor.schedule(previous::shutdown, delay, TimeUnit.MILLISECONDS);
        graceTasks.add(future);
    }

    /**
     * 按 jar 内的 class 条目登记组件。不走宿主 classpath，没有目录条目也能找到类。
     */
    private static int registerComponents(AnnotationConfigApplicationContext child, ClassLoader classLoader,
                                          ZipStructure structure, String basePackage) {
        String prefix = basePackage.replace('.', '/') + "/";
        int registered = 0;
        for (ZipStructure.ZipEntry entry : structure.entries()) {
            String name = entry.name();
            if (entry.directory() || name.indexOf('$') >= 0 || !name.endsWith(".class") || !name.startsWith(prefix)) {
                continue;
            }
            String className = name.substring(0, name.length() - ".class".length()).replace('/', '.');
            Class<?> type;
            try {
                type = Class.forName(className, false, classLoader);
            } catch (Throwable ex) {
                throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR, "插件类无法加载: " + className, ex);
            }
            if (type.isInterface() || type.isAnnotation()
                    || Objects.isNull(AnnotationUtils.findAnnotation(type, Component.class))) {
                continue;
            }
            child.register(type);
            registered++;
        }
        return registered;
    }

    private static byte[] readJar(Path jarPath) {
        try {
            return Files.readAllBytes(jarPath);
        } catch (IOException ex) {
            throw new FrameworkException(PluginReason.PLUGIN_RUNTIME_ERROR, "插件包不可读: " + jarPath, ex);
        }
    }

    private static void closeQuietly(@Nullable AnnotationConfigApplicationContext child,
                                     @Nullable PluginClassLoader classLoader) {
        if (Objects.nonNull(child)) {
            try {
                child.close();
            } catch (RuntimeException ignored) {
                // 失败路径继续关 ClassLoader
            }
        }
        if (Objects.nonNull(classLoader)) {
            try {
                classLoader.close();
            } catch (IOException ignored) {
                // 句柄已尽力关闭
            }
        }
    }

    /**
     * 一次装载得到的隔离实例。
     */
    public static final class PluginInstance {

        private final PluginDescriptor descriptor;
        private final String basePackage;
        private final PluginClassLoader classLoader;
        private final AnnotationConfigApplicationContext context;
        private final AtomicBoolean closed = new AtomicBoolean();

        private PluginInstance(PluginDescriptor descriptor, String basePackage, PluginClassLoader classLoader,
                               AnnotationConfigApplicationContext context) {
            this.descriptor = descriptor;
            this.basePackage = basePackage;
            this.classLoader = classLoader;
            this.context = context;
        }

        /**
         * 返回插件描述。
         *
         * @return 结果
         */
        public PluginDescriptor descriptor() {
            return descriptor;
        }

        /**
         * 返回扫描的基础包。
         *
         * @return 文本
         */
        public String basePackage() {
            return basePackage;
        }

        /**
         * 返回插件类加载器。
         *
         * @return 结果
         */
        public PluginClassLoader classLoader() {
            return classLoader;
        }

        /**
         * 返回当前上下文。
         *
         * @return 结果
         */
        public AnnotationConfigApplicationContext context() {
            return context;
        }

        /**
         * 关闭子上下文和 ClassLoader。重复调用无效果。
         */
        public void shutdown() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            try {
                context.close();
            } catch (RuntimeException ignored) {
                // 继续关 ClassLoader
            }
            try {
                classLoader.close();
            } catch (IOException ignored) {
                // 句柄已尽力关闭
            }
        }
    }
}
