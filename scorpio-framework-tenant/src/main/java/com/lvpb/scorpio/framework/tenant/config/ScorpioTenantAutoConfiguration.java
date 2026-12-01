package com.lvpb.scorpio.framework.tenant.config;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.tenant.handler.ScorpioTenantLineHandler;
import com.lvpb.scorpio.framework.tenant.handler.TenantEntityTableScanner;
import com.lvpb.scorpio.framework.tenant.provision.DefaultTenantProvisionService;
import com.lvpb.scorpio.framework.tenant.provision.TenantProvisionService;
import com.lvpb.scorpio.framework.tenant.resolver.TenantIsolationResolver;
import com.lvpb.scorpio.framework.tenant.resolver.TenantRequestResolver;
import com.lvpb.scorpio.framework.tenant.spi.PolicyTenantDecider;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import com.lvpb.scorpio.framework.tenant.executor.TenantExecutor;
import com.lvpb.scorpio.framework.tenant.web.IgnoreTenantAspect;
import com.lvpb.scorpio.framework.tenant.web.TenantDatabaseRoutingFilter;
import com.lvpb.scorpio.framework.tenant.web.TenantWebFilter;
import jakarta.servlet.FilterRegistration;
import jakarta.servlet.ServletContext;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * tenant 模块自动装配（16 号规格）
 *
 * <p><b>装配分层</b>：基础层（行级/事件/门面——不依赖 servlet/datasource）+
 * Web 层（@ConditionalOnClass(servlet)——纯 job 进程自动跳过）+
 * DATABASE 分支（datasource optional 运行期探测，缺失报 10020050103）。</p>
 *
 * <p><b>启动校验</b>（SmartInitializingSingleton）：
 * 全局 isolation-mode=DATABASE 时校验 datasource 在场 + TenantProvider Bean 存在
 * （10020050104）；租户级运行时覆盖的 DATABASE 由 Resolver 判定后
 * Provision/Filter 惰性校验。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.tenant", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioTenantProperties.class)
public class ScorpioTenantAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;

    private final ScorpioTenantProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         模块配置面
     */
    public ScorpioTenantAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                          @NonNull ScorpioTenantProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    // ==================== 基础层（行级改写） ====================

    /**
     * 租户表扫描器（继承判定——启动扫描+WARN 兜底）。
     *
     * @return 扫描器
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantEntityTableScanner tenantEntityTableScanner() {
        return new TenantEntityTableScanner();
    }

    /**
     * 租户行级处理器（双严格度唯一裁决点）。
     *
     * <p>policy 接线（26 号 Q-C）：decider Provider 可空——policy 缺席时判
     * null 走原租户语义（policy 是增强非前置）。</p>
     *
     * @param scanner              租户表扫描器
     * @param policyDeciderProvider 策略租户判读 Provider（可空）
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public ScorpioTenantLineHandler scorpioTenantLineHandler(
            TenantEntityTableScanner scanner,
            org.springframework.beans.factory.ObjectProvider<PolicyTenantDecider> policyDeciderProvider) {
        return new ScorpioTenantLineHandler(properties, scanner, policyDeciderProvider.getIfAvailable());
    }

    /**
     * MP 租户拦截器（批次 4：mybatis 编排 Bean 以收集模式插入预留位①——
     * 行级无条件装配，Q-T05② 修正：一库多租户防串域）。
     *
     * @param handler 行级处理器
     * @return 拦截器
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantLineInnerInterceptor tenantLineInnerInterceptor(ScorpioTenantLineHandler handler) {
        return new TenantLineInnerInterceptor(handler);
    }

    /**
     * 模式判定唯一判定点。
     *
     * @param tenantProvider 租户提供者（可空——ObjectProvider 解析）
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantIsolationResolver tenantIsolationResolver(org.springframework.beans.factory.ObjectProvider<TenantProvider> tenantProvider) {
        return new TenantIsolationResolver(properties, tenantProvider.getIfAvailable());
    }

    // ==================== 事件与门面 ====================

    /**
     * 租户开通门面（机制编排+事件发布；业务一行调用）。
     * <p>@ConditionalOnClass(name) 字符串探测（optional 依赖红线：方法签名泛型
     * 引用 datasource 类——缺类场景解析签名即 TypeNotPresentException 炸启动，
     * 2026-10-31 example-tenant 实测回填）——仅引 tenant 不引 datasource 的
     * FIELD-only 项目不装本 Bean（Provision 职责含租户库开通/迁移）。</p>
     *
     * @param eventPublisher          事件发布器
     * @param isolationResolver       模式判定器
     * @param tenantProvider          租户提供者
     * @param dataSourceManagerProvider datasource 能力（optional 懒取）
     * @param orchestratorProvider    迁移编排（optional 懒取）
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager")
    public TenantProvisionService tenantProvisionService(
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            TenantIsolationResolver isolationResolver,
            org.springframework.beans.factory.ObjectProvider<TenantProvider> tenantProvider,
            org.springframework.beans.factory.ObjectProvider<com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager> dataSourceManagerProvider,
            org.springframework.beans.factory.ObjectProvider<com.lvpb.scorpio.framework.datasource.migration.MultiDsFlywayOrchestrator> orchestratorProvider) {
        return new DefaultTenantProvisionService(eventPublisher, isolationResolver,
                tenantProvider.getIfAvailable(), dataSourceManagerProvider, orchestratorProvider);
    }

    /**
     * 越租户切面（core Scope 语法糖）。@ConditionalOnClass(name) 字符串探测
     * （optional 依赖红线：切面类引用 AspectJ——无 AOP 环境（未引 spring-boot-
     * starter-aop）时类反射即 NoClassDefFoundError 炸启动，2026-10-31
     * example-tenant 实测回填）——切面退场后 @IgnoreTenant 注解为无害标记
     * （需 AOP 的项目自引 aop starter）。
     *
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "org.aspectj.lang.ProceedingJoinPoint")
    public IgnoreTenantAspect ignoreTenantAspect() {
        return new IgnoreTenantAspect();
    }

    // ==================== Web 层（servlet 探测） ====================

    /**
     * 会话链解析默认实现。dev-header-resolver-enabled=true 时让位
     * （反条件——解析器"替换"语义：同接口仅一 Bean，避免 tenantWebFilter
     * 单注入歧义；2026-10-31 example-tenant 实测 bug 回填：双 Bean 同存
     * 导致启动失败 "expected single matching bean but found 2"）。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean(TenantRequestResolver.class)
    @ConditionalOnProperty(prefix = "scorpio.tenant", name = "dev-header-resolver-enabled",
            havingValue = "false", matchIfMissing = true)
    public TenantRequestResolver sessionTenantRequestResolver() {
        return new com.lvpb.scorpio.framework.tenant.resolver.SessionTenantRequestResolver();
    }

    /**
     * Dev Header 解析（Q-T08 安全红线：仅 dev 显式开启替换默认解析——
     * 优先于会话链以支持 auth 未落地期间的租户模拟）。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.tenant", name = "dev-header-resolver-enabled", havingValue = "true")
    public TenantRequestResolver devHeaderTenantRequestResolver() {
        return new com.lvpb.scorpio.framework.tenant.resolver.DevHeaderTenantRequestResolver();
    }

    /**
     * 租户 Web 过滤器（解析链+status 防线；order=15——认证之后安全头之前）。
     *
     * @param requestResolver 解析策略
     * @param tenantProvider  租户提供者（可空）
     * @return 注册器
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
    @ConditionalOnMissingBean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<TenantWebFilter> tenantWebFilter(
            TenantRequestResolver requestResolver,
            org.springframework.beans.factory.ObjectProvider<TenantProvider> tenantProvider) {
        TenantWebFilter filter = new TenantWebFilter(requestResolver, tenantProvider.getIfAvailable(), properties);
        org.springframework.boot.web.servlet.FilterRegistrationBean<TenantWebFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setOrder(15);
        registration.setName("tenantWebFilter");
        return registration;
    }

    // ==================== DATABASE 库级路由（41 号遗留③补齐——16 号 Q-T05） ====================

    /**
     * 租户执行模板（编程式双轨——后台任务/定时作业/消息消费场景的
     * "以指定租户身份执行"原子三件套：上下文写入+库路由+finally 双清理）。
     *
     * <p>FIELD 模式（无 datasource）形态：无参构造——纯租户上下文模板，
     * 行级改写仍生效。DATABASE 形态由下方嵌套类覆盖（嵌套类先于外层注册，
     * 外层 @ConditionalOnMissingBean 让位——解析顺序经实测验证）。</p>
     *
     * @return 执行模板
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantExecutor tenantExecutor() {
        return new TenantExecutor();
    }

    /**
     * DATABASE 路由层（Filter 自动式 + Executor 库路由形态）。
     *
     * <p><b>嵌套类隔离（F23 教训固化——optional 依赖 Bean 一律嵌套配置类）：</b>
     * datasource 对 tenant 为 optional；dynamic-ds 的
     * DynamicDataSourceContextHolder 类缺席时本嵌套类整体跳过（类级
     * name 字符串守护，ASM 判类不加载），外层签名永不触达该类型。
     * 类在场时装配：RoutingFilter（order=16——TenantWebFilter=15 写租户
     * 上下文之后、安全头 +20 之前）与库路由版 TenantExecutor（覆盖外层
     * 纯上下文形态）。</p>
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder")
    static class DatabaseRoutingConfiguration {

        /**
         * dynamic-ds 栈操作路由器（DatasourceKeyRouter 函数接口实现）。
         */
        private static final TenantDatabaseRoutingFilter.DatasourceKeyRouter DYNAMIC_DS_ROUTER =
                new TenantDatabaseRoutingFilter.DatasourceKeyRouter() {
                    @Override
                    public void push(String dsKey) {
                        com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder.push(dsKey);
                    }

                    @Override
                    public void poll() {
                        com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder.poll();
                    }
                };

        /**
         * 租户库路由过滤器（DATABASE 模式请求期路由——dsKey 入栈/弹栈）。
         *
         * <p>servlet 缺席（纯 job 进程）不注册——方法级守护与外层
         * tenantWebFilter 同款模式。<b>@ConditionalOnBean(TenantProvider)
         * 守护原因：</b>dynamic-ds 在场（类级条件满足）但 FIELD 模式未注册
         * Provider 时不应装配路由层——DATABASE 模式的 Provider 必需性由
         * afterSingletonsInstantiated 启动校验兜底（10020050104），本层
         * 让位不重复判定（模式级 SPI 必需性单点纪律）。</p>
         *
         * @param tenantProvider    租户提供者（在场——@ConditionalOnBean 保证）
         * @param isolationResolver 模式判定器
         * @param properties        模块配置面
         * @return 注册器
         */
        @Bean
        @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
        @ConditionalOnBean(TenantProvider.class)
        @ConditionalOnMissingBean(name = "tenantDatabaseRoutingFilter")
        public org.springframework.boot.web.servlet.FilterRegistrationBean<TenantDatabaseRoutingFilter> tenantDatabaseRoutingFilter(
                TenantProvider tenantProvider,
                TenantIsolationResolver isolationResolver,
                ScorpioTenantProperties properties) {
            TenantDatabaseRoutingFilter filter = new TenantDatabaseRoutingFilter(
                    DYNAMIC_DS_ROUTER, tenantProvider, properties, isolationResolver);
            org.springframework.boot.web.servlet.FilterRegistrationBean<TenantDatabaseRoutingFilter> registration =
                    new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
            registration.setOrder(16);
            registration.setName("tenantDatabaseRoutingFilter");
            return registration;
        }

        /**
         * 库路由版执行模板（覆盖外层纯上下文形态——嵌套类先注册，外层让位）。
         *
         * <p>@ConditionalOnBean(TenantProvider) 与 Filter 同源：FIELD 模式
         * 用外层纯上下文形态。</p>
         *
         * @param tenantProvider 租户提供者
         * @return 执行模板（DATABASE 形态）
         */
        @Bean
        @ConditionalOnBean(TenantProvider.class)
        @ConditionalOnMissingBean
        public TenantExecutor tenantDatabaseExecutor(TenantProvider tenantProvider) {
            return new TenantExecutor(DYNAMIC_DS_ROUTER, tenantProvider);
        }
    }

    /**
     * 启动校验与自知日志：全局 DATABASE 模式的 datasource/Provider 必需性。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (properties.getIsolationMode() == TenantIsolationMode.DATABASE) {
            // datasource 模块类存在性探测（optional 依赖——字符串类名反射探测，
            // 不得编译期 .class 引用：缺类场景直接 TypeNotPresentException 炸启动；
            // 2026-10-31 example-tenant 实测 bug 回填——仅引 tenant 不引 datasource）
            Class<?> managerClass;
            try {
                managerClass = Class.forName(
                        "com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager");
            } catch (ClassNotFoundException ex) {
                throw new FrameworkException(TenantReason.DATASOURCE_MODULE_REQUIRED);
            }
            if (applicationContext.getBeanNamesForType(managerClass).length == 0) {
                throw new FrameworkException(TenantReason.DATASOURCE_MODULE_REQUIRED);
            }
            if (applicationContext.getBeanNamesForType(TenantProvider.class).length == 0) {
                throw new FrameworkException(TenantReason.TENANT_PROVIDER_REQUIRED);
            }
        }
        log.info("[scorpio] tenant {} 已装配（隔离模式 {} | multi-tenant {} | 实体四层 | 继承判定 | 双严格度 | Provision 门面 | policy 接线 {}）",
                VersionUtils.resolveRevision(ScorpioTenantAutoConfiguration.class),
                properties.getIsolationMode(), properties.isMultiTenant(),
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(PolicyTenantDecider.class).getIfAvailable()));
    }
}
