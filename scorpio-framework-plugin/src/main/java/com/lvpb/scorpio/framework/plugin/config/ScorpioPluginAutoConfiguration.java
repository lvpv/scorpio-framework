package com.lvpb.scorpio.framework.plugin.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptor;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorReader;
import com.lvpb.scorpio.framework.plugin.descriptor.PluginDescriptorValidator;
import com.lvpb.scorpio.framework.plugin.feature.CommunityFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateAspect;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateWebInterceptor;
import com.lvpb.scorpio.framework.plugin.runtime.PluginRequestRouter;
import com.lvpb.scorpio.framework.plugin.runtime.PluginRuntimeManager;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.Stream;

/**
 * plugin 模块自动装配（38 号 Q7——协议层无条件+宿主层条件化+自知六维）。
 *
 * <p><b>装配两层</b>（Q7 裁决）：</p>
 * <ul>
 *   <li><b>协议层</b>（enabled 即装）：FeatureGate（SPI——许可驱动实现归业务授权层
 *       Gate / 缺席 Community 缺省——fail-open）+ 四点门禁之①②
 *       （HTTP 拦截器 + Service AOP 切面；③④ Job/MQ 注册期检查归
 *       job/mq optional 在场的装配接点）+ ZIP 校验件（静态工具无 Bean）；</li>
 *   <li><b>宿主层</b>（host-enabled 判定）：PluginRuntimeManager +
 *       PluginRequestRouter——auto 语义为扫 descriptor-dir（目录存在且含
 *       合法描述→装配并逐个装载 IN_PROCESS 插件；否则跳过+WARN——
 *       纯协议件项目零负担）；true/false 显式强制。</li>
 * </ul>
 *
 * <p><b>批 9 后置补齐说明</b>：本类在批 0~8+ZIP 补批中遗漏（imports 注册
 * 悬空——@EnableConfigurationProperties 缺失使全部配置不生效、四点门禁
 * 无 Bean、自知未打）——用户指正后补齐。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = PluginConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioPluginProperties.class)
public class ScorpioPluginAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioPluginProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面
     */
    public ScorpioPluginAutoConfiguration(ApplicationContext applicationContext,
                                         ScorpioPluginProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    // ==================== 协议层（无条件） ====================

    /**
     * FeatureGate 缺省（社区形态——非 ee. 全开 ee. 全关）。
     *
     * <p>Q3 检查模式消费说明：STRICT（缺省）由 {@link FeatureGateAspect}
     * 每次调用检查；STARTUP 档下 Aspect 的 isEnabled 是纯内存判定
     * （Gate 实现不变——启动后结果恒定即语义等价[Q3 裁决"许可恒定声明"]）。</p>
     *
     * @return 功能门禁
     */
    @Bean
    @ConditionalOnMissingBean(FeatureGate.class)
    public FeatureGate featureGate() {
        // B-6-3：License 商业授权（信封/载荷/运行时 Gate）迁出至管理中心——
        // 框架层只保留 FeatureGate SPI + 社区缺省（非 ee. 全开 ee. 全关）。
        // 企业授权门禁由业务注册 FeatureGate Bean 接管（业务 Bean 恒优先——
        // @ConditionalOnMissingBean 让路），商业许可的读取/验签/降级策略
        // （原三分支：无文件社区/验签通过 Runtime/失败 WARN 降级 fail-open）
        // 归业务授权层自决。
        return new CommunityFeatureGate();
    }

    /**
     * Service AOP 门禁切面（四点之②——@annotation 切点未标注零织入）。
     *
     * @param featureGate 功能门禁
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public FeatureGateAspect featureGateAspect(FeatureGate featureGate) {
        return new FeatureGateAspect(featureGate);
    }

    /**
     * HTTP 门禁拦截器注册（四点之①——经 WebMvcConfigurer 挂 MVC 链）。
     *
     * @param featureGate 功能门禁
     * @return WebMvc 配置
     */
    @Bean
    @ConditionalOnMissingBean(name = "featureGateWebConfigurer")
    public WebMvcConfigurer featureGateWebConfigurer(FeatureGate featureGate) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(@NonNull InterceptorRegistry registry) {
                registry.addInterceptor(new FeatureGateWebInterceptor(featureGate))
                        .addPathPatterns("/**");
            }
        };
    }

    // ==================== 宿主层（host-enabled 判定） ====================

    /**
     * 插件运行时管理器（宿主三件套之二——IN_PROCESS 子上下文生命周期）。
     *
     * <p>装配判定（host-enabled，经 {@link OnPluginHostCondition} 三态求值）：
     * auto=扫 descriptor-dir 有合法描述才装；false=显式跳过；true=强制装配
     * （目录空则只装 Manager 不装载插件）。条件不成立时 Bean 不注册
     * （纯协议件零负担——不产生 NullBean）。</p>
     *
     * <p>P0-4 修复：destroyMethod="shutdownAll" 挂入 Spring 停机链——此前
     * 无任何接线，宿主关闭时全部插件子上下文与 ClassLoader 不回收。</p>
     *
     * @return 运行时管理器
     */
    @Bean(destroyMethod = "shutdownAll")
    @Conditional(OnPluginHostCondition.class)
    @ConditionalOnMissingBean
    public PluginRuntimeManager pluginRuntimeManager() {
        PluginRuntimeManager manager = new PluginRuntimeManager(applicationContext);
        // auto 扫描发现的描述登记待装载（启动收口 loadPending 统一装载）；
        // true 强制形态下目录可能为空——空清单即零插件
        scanDescriptors().forEach(manager::markPending);
        return manager;
    }

    /**
     * 插件请求路由器（宿主三件套之三——/plugin/{id}/** 解析门面）。
     *
     * @param runtimeManager 运行时管理器（宿主在场才未 Bean 才走到本方法）
     * @return 路由器
     */
    @Bean
    @ConditionalOnBean(PluginRuntimeManager.class)
    @ConditionalOnMissingBean
    public PluginRequestRouter pluginRequestRouter(PluginRuntimeManager runtimeManager) {
        return new PluginRequestRouter(runtimeManager);
    }

    /**
     * 宿主三态条件（P1-6 修复：替代返回 null 的 NullBean 形态——条件不成立
     * 时 Bean 整体不注册，业务可 @ConditionalOnBean 正常探测）。
     *
     * <p>true→成立；false→不成立；auto（缺省）→扫 descriptor-dir 含合法
     * 描述才成立。条件求值在配置类处理期（目录扫描轻量——与既有
     * scanDescriptors 同源逻辑）。</p>
     */
    static class OnPluginHostCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String hostEnabled = context.getEnvironment()
                    .getProperty("scorpio.plugin.runtime.host-enabled", "auto");
            if ("false".equalsIgnoreCase(hostEnabled)) {
                return false;
            }
            if ("true".equalsIgnoreCase(hostEnabled)) {
                return true;
            }
            String descriptorDir = context.getEnvironment()
                    .getProperty("scorpio.plugin.descriptor-dir",
                            "plugins");
            return !scanDescriptorsFrom(context, descriptorDir).isEmpty();
        }

        /**
         * 条件期描述扫描（与装配类 scanDescriptors 同规则——静态形态免 Bean 依赖）。
         */
        private List<PluginDescriptor> scanDescriptorsFrom(ConditionContext context, String descriptorDir) {
            List<PluginDescriptor> descriptors = new ArrayList<>();
            Path dir = Path.of(descriptorDir);
            if (!Files.isDirectory(dir)) {
                return descriptors;
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(file -> file.getFileName().toString().endsWith(".json"))
                        .forEach(file -> {
                            try {
                                String json = Files.readString(file);
                                descriptors.add(PluginDescriptorReader.read(json));
                            } catch (Exception e) {
                                // 非法描述跳过（与启动装载同容错）
                            }
                        });
            } catch (IOException e) {
                // 目录不可读——auto 判定为空
            }
            return descriptors;
        }
    }

    // ==================== 启动收口：自知 ====================

    @Override
    public void afterSingletonsInstantiated() {
        FeatureGate gate = applicationContext.getBean(FeatureGate.class);
        PluginRequestRouter router = applicationContext.getBeanProvider(PluginRequestRouter.class).getIfAvailable();
        PluginRuntimeManager manager = applicationContext.getBeanProvider(PluginRuntimeManager.class).getIfAvailable();
        log.info("[scorpio] plugin {} 已装配（门禁: {}·{} | 许可: {} | 宿主: {} | "
                        + "插件目录: {} | ZIP 限额: {}/{} MiB | 运行时异常: fail-open）",
                VersionUtils.resolveRevision(ScorpioPluginAutoConfiguration.class),
                properties.getFeatureGate().getCheckMode(), gate.edition(),
                gate instanceof CommunityFeatureGate ? "社区缺省" : "业务 Gate（SPI 接管）",
                ObjectUtil.isNotNull(manager) ? "运行中（" + manager.size() + " 插件）" : "未装配",
                properties.getDescriptorDir(),
                properties.getPackageLimits().getMaxPackageSize() / 1024 / 1024,
                properties.getPackageLimits().getMaxTotalUnpacked() / 1024 / 1024);
        if (ObjectUtil.isNotNull(router)) {
            log.info("[scorpio][plugin] 请求路由器已装配（/plugin/{id}/** 解析门面）");
        }
        // 装载 pending 插件（auto 扫描发现的——IN_PROCESS 全链）
        if (ObjectUtil.isNotNull(manager)) {
            manager.loadPending(properties.getDescriptorDir());
        }
    }

    // ==================== 内部 ====================

    /**
     * 扫描插件目录（auto 判定的依据——描述+jar 对存在才算合法）。
     */
    private List<PluginDescriptor> scanDescriptors() {
        Path dir = Path.of(properties.getDescriptorDir());
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<PluginDescriptor> descriptors = new ArrayList<>();
        try (Stream<Path> jars = Files.list(dir)) {
            jars.filter(p -> p.toString().endsWith(".jar")).forEach(jar -> {
                try (java.util.jar.JarFile jarFile = new java.util.jar.JarFile(jar.toFile())) {
                    java.util.jar.JarEntry entry = jarFile.getJarEntry(
                            PluginConstants.DESCRIPTOR_PATH.substring("META-INF/".length()));
                    if (ObjectUtil.isNull(entry)) {
                        return;
                    }
                    byte[] bytes = jarFile.getInputStream(entry).readAllBytes();
                    PluginDescriptor descriptor = PluginDescriptorReader.read(
                            new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
                    PluginDescriptorValidator.validate(descriptor);
                    descriptors.add(descriptor);
                } catch (Exception e) {
                    log.warn("[scorpio][plugin] 插件描述读取失败（跳过）: {} - {}", jar.getFileName(), e.getMessage());
                }
            });
        } catch (IOException e) {
            log.warn("[scorpio][plugin] 插件目录扫描失败: {} - {}", dir, e.getMessage());
        }
        return descriptors;
    }
}
