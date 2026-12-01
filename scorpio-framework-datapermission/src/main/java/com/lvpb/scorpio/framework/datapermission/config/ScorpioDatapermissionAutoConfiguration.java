package com.lvpb.scorpio.framework.datapermission.config;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.datapermission.core.DataScopeHandler;
import com.lvpb.scorpio.framework.datapermission.exception.DatapermissionReason;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopePredicateProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import com.lvpb.scorpio.framework.datapermission.spi.OrgClosureProvider;
import com.lvpb.scorpio.framework.datapermission.spi.RegionProvider;
import com.lvpb.scorpio.framework.datapermission.core.IgnoreDataScopeAspect;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import com.lvpb.scorpio.framework.datapermission.filter.DataScopeRequestCleanerFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;

/**
 * datapermission 模块自动装配（19 号规格）
 *
 * <p><b>装配形态</b>：模块提供 MP 官方 {@code DataPermissionInterceptor} Bean
 * （{@code @ConditionalOnMissingBean} 业务可定制）——由 mybatis 编排的预留位经
 * ObjectProvider 收集挂载（19 号 Q7 裁决序：tenant → datapermission → 分页）。
 * 依赖 mybatis（编译）而非 mybatis 依赖本模块——单向边界。</p>
 *
 * <p><b>S-Fail 红线</b>（启动校验）：模块启用但四必需 SPI 任一缺失 → 启动失败
 * （DatapermissionReason.SPI_PROVIDER_REQUIRED——06 号三策略之 S-Fail）。
 * 自定义码 Provider（100+）为可选集合——空集合合法（无自定义码业务零成本）。</p>
 *
 * <p><b>Q3-B 通道</b>：@IgnoreDataScope 切面装配（aspectjweaver 在场才生效——
 * 无 AOP 环境注解退化为无害标记，与 tenant @IgnoreTenant 同哲学）。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.datapermission", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioDatapermissionProperties.class)
public class ScorpioDatapermissionAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     */
    public ScorpioDatapermissionAutoConfiguration(@NonNull ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 核心处理器（MP MultiDataPermissionHandler 实现——SELECT/UPDATE/DELETE 全覆盖）。
     *
     * @param configProvider    表配置 SPI
     * @param userProvider      用户范围 SPI
     * @param orgClosureProvider 部门子树 SPI
     * @param regionProvider    区划 SPI
     * @param customProviders   自定义码 Provider 集（容器收集——可空）
     * @param properties        配置面
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public DataScopeHandler dataScopeHandler(
            DataScopeConfigProvider configProvider,
            DataScopeUserProvider userProvider,
            OrgClosureProvider orgClosureProvider,
            RegionProvider regionProvider,
            ObjectProvider<DataScopePredicateProvider> customProviders,
            ScorpioDatapermissionProperties properties) {
        List<DataScopePredicateProvider> customs = customProviders.orderedStream().toList();
        return new DataScopeHandler(configProvider, userProvider, orgClosureProvider,
                regionProvider, customs, properties);
    }

    /**
     * MP 官方数据权限拦截器（挂入 mybatis 编排预留位——收集模式，
     * scorpioMybatisPlusInterceptor 经 ObjectProvider 接入）。
     *
     * @param handler 处理器
     * @return 官方拦截器
     */
    @Bean
    @ConditionalOnMissingBean
    public DataPermissionInterceptor dataPermissionInterceptor(DataScopeHandler handler) {
        DataPermissionInterceptor interceptor = new DataPermissionInterceptor();
        interceptor.setDataPermissionHandler(handler);
        log.info("[scorpio] datapermission: MP 官方 DataPermissionInterceptor 已创建（待 mybatis 编排收集）");
        return interceptor;
    }

    /**
     * 用@IgnoreDataScope 切面（Q3-B 通道——对齐 tenant IgnoreTenantAspect 先例）。
     *
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public IgnoreDataScopeAspect ignoreDataScopeAspect() {
        return new IgnoreDataScopeAspect();
    }

    /**
     * 请求出口清理 Filter（P1-31 修复：请求级缓存 ThreadLocal 的 finally 兜底——
     * 此前仅 AOP/编程式两清理点，普通请求写入后线程池复用读到 stale 范围；
     * servlet 在场才装[name 形式——纯 job 进程跳过]，order 最高优先级先入后出
     * 覆盖全部请求路径）。
     *
     * @return Filter 注册器
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
    @ConditionalOnMissingBean(name = "dataScopeRequestCleanerFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<DataScopeRequestCleanerFilter> dataScopeRequestCleanerFilter() {
        org.springframework.boot.web.servlet.FilterRegistrationBean<DataScopeRequestCleanerFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(new DataScopeRequestCleanerFilter());
        registration.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 5);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * S-Fail 红线启动校验：四必需 SPI 任一缺失 → 拒绝启动。
     */
    @Override
    public void afterSingletonsInstantiated() {
        checkSpi(DataScopeConfigProvider.class, "DataScopeConfigProvider（表→列映射）");
        checkSpi(DataScopeUserProvider.class, "DataScopeUserProvider（用户→范围集）");
        checkSpi(OrgClosureProvider.class, "OrgClosureProvider（部门子树谓词）");
        checkSpi(RegionProvider.class, "RegionProvider（区划子树编码）");
        long customs = applicationContext.getBeanNamesForType(DataScopePredicateProvider.class).length;
        log.info("[scorpio] datapermission {} 已装配（范围并集 | 7 内置值 + {} 自定义码 | "
                        + "缺列降级 SELF | 未配置表策略: {} | SELECT/UPDATE/DELETE 三路改写）",
                VersionUtils.resolveRevision(ScorpioDatapermissionAutoConfiguration.class),
                customs, applicationContext.getBean(ScorpioDatapermissionProperties.class)
                        .getUnconfiguredTablePolicy());
    }

    /**
     * 单 SPI 校验。
     */
    private void checkSpi(Class<?> spiClass, String description) {
        if (applicationContext.getBeanNamesForType(spiClass).length == 0) {
            log.error("[scorpio] datapermission S-Fail：必需 SPI 缺失 —— {}", description);
            throw new FrameworkException(DatapermissionReason.SPI_PROVIDER_REQUIRED);
        }
    }
}
