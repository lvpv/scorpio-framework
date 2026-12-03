package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthExcludePaths;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.bridge.AuthTokenListenerBridge;
import com.lvpb.scorpio.framework.auth.strategy.LoginStrategy;
import com.lvpb.scorpio.framework.auth.resolver.NativeTokenResolver;
import com.lvpb.scorpio.framework.auth.bridge.PermissionBridge;
import com.lvpb.scorpio.framework.auth.resolver.UnifiedTokenResolver;
import com.lvpb.scorpio.framework.auth.exception.AuthReason;
import com.lvpb.scorpio.framework.auth.filter.ExecuteIdentityFilter;
import com.lvpb.scorpio.framework.auth.filter.IpAccessFilter;
import cn.dev33.satoken.config.SaTokenConfig;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenSettingsManager;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.ip.IpAccessRuleSource;
import com.lvpb.scorpio.framework.auth.spi.policy.PolicyAuthDecider;
import com.lvpb.scorpio.framework.auth.spi.satoken.SaTokenSettingsProvider;
import org.springframework.context.annotation.Primary;
import cn.dev33.satoken.dao.SaTokenDao;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;
import com.lvpb.scorpio.framework.auth.bridge.ApiKeyDataLoaderBridge;
import com.lvpb.scorpio.framework.auth.exception.SaTokenExceptionAdvice;
import com.lvpb.scorpio.framework.auth.facade.LoginResultEnhancer;
import com.lvpb.scorpio.framework.auth.resolver.ApiKeyResolver;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;
import com.lvpb.scorpio.framework.crypto.password.BcryptPasswordEncoder;

/**
 * auth 模块自动装配（17 号规格）
 *
 * <p>零端点纪律：不注册任何 HTTP 端点——业务/平台封装暴露。
 * SaInterceptor 双职责合一（注解驱动 + global-check 路由拦截）。</p>
 *
 * <p>启动校验：AuthProvider 缺失即失败（必需 SPI 无默认红线）。</p>
 *
 * @author lvpb
 */
@Slf4j
@RequiredArgsConstructor
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.auth", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioAuthProperties.class)
public class ScorpioAuthAutoConfiguration implements SmartInitializingSingleton {

    /** 应用上下文 */
    private final @NonNull ApplicationContext applicationContext;
    /** 配置面 */
    private final @NonNull ScorpioAuthProperties properties;

    /**
     * 必需 SPI 校验 + 密码散列 holder 注入 + 启动自知日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (applicationContext.getBeanNamesForType(AuthProvider.class).length == 0) {
            throw new FrameworkException(AuthReason.AUTH_PROVIDER_REQUIRED);
        }
        // holder 注入（此阶段全部单例已就绪——同类型解析无环；业务覆盖 Bean 时门面跟随覆盖实现）
        com.lvpb.scorpio.framework.auth.strategy.PasswordHasherDelegate.init(
                applicationContext.getBeanProvider(
                        com.lvpb.scorpio.framework.core.contract.PasswordEncoder.class)
                        .getIfAvailable(BcryptPasswordEncoder::instance));
        // 官方：@Primary SaTokenConfig 基线 + SaStrategy.getSaTokenConfig（SPI 可运营覆盖）
        applicationContext.getBeanProvider(SaTokenSettingsManager.class)
                .ifAvailable(SaTokenSettingsManager::install);
        log.info("[scorpio] auth {} 已装配（Sa-Token 薄壳 | 复合 loginId | 策略注册表[SPI 全归业务] | "
                        + "权限双档 {} | global-check {} | IP 管控 {} | ApiKey 机器身份 {} | policy 接线 {} | "
                        + "Sa-Token 设置 SPI {}）",
                VersionUtils.resolveRevision(ScorpioAuthAutoConfiguration.class),
                properties.getPermissionSource(),
                properties.isGlobalCheck(),
                applicationContext.getBeanNamesForType(IpAccessRuleSource.class).length > 0 ? "ON" : "OFF",
                applicationContext.getBeanNamesForType(ApiKeyProvider.class).length > 0 ? "ON" : "OFF",
                applicationContext.getBeanNamesForType(PolicyAuthDecider.class).length > 0
                        ? "策略鉴权判读" : "缺席（原鉴权语义）",
                applicationContext.getBeanNamesForType(SaTokenSettingsProvider.class).length > 0
                        ? "ON" : "OFF");
    }

    /**
     * Sa-Token 静态配置（官方方式 2：{@code @Bean @Primary}，压过 starter 默认 Bean）。
     *
     * @return 框架基线配置
     */
    @Bean
    @Primary
    public SaTokenConfig scorpioSaTokenConfig() {
        return SaTokenSettingsManager.createBaselineConfig();
    }

    /**
     * Sa-Token 可运营设置管理器（SPI → 改 active 配置 + SaStrategy）。
     *
     * @param provider SPI
     * @param config   @Primary 基线 Bean
     * @return 管理器
     */
    @Bean
    @ConditionalOnMissingBean
    public SaTokenSettingsManager saTokenSettingsManager(
            ObjectProvider<SaTokenSettingsProvider> provider,
            SaTokenConfig config) {
        return new SaTokenSettingsManager(provider, config);
    }

    /**
     * 权限桥（StpInterface→AuthProvider——六桥之一）。
     *
     * @param authProvider 业务 SPI
     * @return 权限桥
     */
    @Bean
    @ConditionalOnMissingBean(cn.dev33.satoken.stp.StpInterface.class)
    public PermissionBridge permissionBridge(AuthProvider authProvider) {
        return new PermissionBridge(authProvider, properties);
    }

    /**
     * sa-token 异常转译 Advice（NotLogin→401 / NotPermission、NotRole→403）。
     *
     * @return 转译 Advice
     */
    @Bean
    @ConditionalOnClass(name = "org.springframework.web.bind.annotation.RestControllerAdvice")
    @ConditionalOnMissingBean
    public SaTokenExceptionAdvice scorpioSaTokenExceptionAdvice() {
        return new SaTokenExceptionAdvice();
    }

    // ==================== SaTokenDao 注册（24 号 Q2——Redisson 直连 + 优雅降级） ====================

    /**
     * SaTokenDao 默认注册（内存 Dao——单实例部署/纯单测环境兜底）。
     *
     * <p><b>注册顺序契约：</b>嵌套 {@link RedissonSaTokenDaoConfiguration} 的同名
     * Bean 先于本方法注册（Spring 解析嵌套配置类先于外层 Bean 方法），Redisson
     * 形态在场时本方法经 {@code @ConditionalOnMissingBean} 自动让位。</p>
     *
     * @return SaTokenDao（sa-token 默认内存实现）
     */
    @Bean
    @ConditionalOnMissingBean(SaTokenDao.class)
    public SaTokenDao saTokenDao() {
        return cn.dev33.satoken.SaManager.getSaTokenDao();
    }

    /**
     * SaTokenDao Redisson 形态（24 号 Q2 裁决：sa-token-redisson 直连
     * RedissonClient——StringCodec 存储与业务 codec 自隔离；
     * sa-token-redis-jackson(2 系) 随退役整体退出）。
     *
     * <p><b>嵌套配置类隔离（41 号后真实项目实测修复——低代码平台批 1 暴露）：</b>
     * sa-token-redisson 在 auth 为 optional，业务未显式引入时其类缺席。此前
     * {@code new SaTokenDaoForRedisson(...)} 直接挂外层 Bean 方法体，且以
     * {@code ObjectProvider.getIfAvailable() != null}（RedissonClient 实例在场）
     * 作分支条件——但两件事并不同源：cache 等模块传递 redisson-spring-boot-starter
     * 使 RedissonClient Bean 在场、而 sa-token-redisson 类仍缺席时（lowcode-server
     * 批 1 实测命中），方法体 {@code new} 触发
     * {@code NoClassDefFoundError: cn/dev33/satoken/dao/SaTokenDaoForRedisson}，
     * 启动即炸。Spring Boot 官方模式：optional 依赖的 Bean 收进
     * {@code @ConditionalOnClass} 类级守护（name 字符串形式——类缺席时嵌套类
     * 整体跳过，外层类签名与方法体永不触达该类型）；类在场而 RedissonClient
     * 缺席时仍回退默认内存 Dao（保持原 S-Degrade 语义）。framework 自带 623
     * 用例因 test 模块 classpath 恒有 sa-token-redisson 而从未暴露。</p>
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "cn.dev33.satoken.dao.SaTokenDaoForRedisson")
    static class RedissonSaTokenDaoConfiguration {

        /**
         * @param redissonProvider RedissonClient Provider（可空——多实例可选语义）
         * @return SaTokenDao（Redisson 直连实现或默认内存实现）
         */
        @Bean
        @ConditionalOnMissingBean(SaTokenDao.class)
        public SaTokenDao saTokenDao(
                org.springframework.beans.factory.ObjectProvider<org.redisson.api.RedissonClient> redissonProvider) {
            org.redisson.api.RedissonClient redisson = redissonProvider.getIfAvailable();
            if (ObjectUtil.isNotNull(redisson)) {
                return new cn.dev33.satoken.dao.SaTokenDaoForRedisson(redisson);
            }
            return cn.dev33.satoken.SaManager.getSaTokenDao();
        }
    }

    // ==================== 密码散列归位（23 号 Q2——PasswordEncoder Bean + PasswordHasher holder） ====================

    /**
     * 密码散列编码器（23 号 Q2 裁决：core 契约 + crypto 实现——业务覆盖 Bean 即换算法；
     * crypto 的 BcryptPasswordEncoder 为默认实现）。
     *
     * <p><b>禁止在 Bean 方法参数上以 ObjectProvider&lt;PasswordEncoder&gt; 自我收集</b>
     * （2026-11-02 全量回归实测回填）：本方法产出的就是 PasswordEncoder——同类型
     * Provider 解析会命中 in-creation 自身 → BeanCurrentlyInCreationException 循环。
     * holder 注入移至 afterSingletonsInstantiated（全部单例就绪后解析，无环）。</p>
     *
     * @return 编码器
     */
    @Bean
    @ConditionalOnMissingBean(com.lvpb.scorpio.framework.core.contract.PasswordEncoder.class)
    public PasswordEncoder scorpioPasswordEncoder() {
        return com.lvpb.scorpio.framework.crypto.password.BcryptPasswordEncoder.instance();
    }

    // ==================== ApiKey 机器身份（2026-11-01 用户裁决迁入——身份引擎双形态） ====================

    /**
     * ApiKey 解析分支（UnifiedTokenResolver 分流——AK- 前缀机器身份 token，
     * 与 NATIVE 会话 token 并入统一解析链）。
     *
     * @return ApiKeyResolver
     */
    @Bean
    @ConditionalOnMissingBean
    public ApiKeyResolver scorpioApiKeyResolver() {
        return new ApiKeyResolver();
    }

    /**
     * ApiKey 数据桥（SaApiKeyDataLoader→ApiKeyProvider——DB 形态激活）。
     * 条件装配：无 ApiKeyProvider SPI 的系统 Bean 不存在（零开销——机器身份
     * 按需引入，身份引擎不强制）。
     *
     * @param apiKeyProvider ApiKey SPI（业务实现——存储自由，推荐 DB+缓存）
     * @return 桥
     */
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(
            com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider.class)
    @ConditionalOnMissingBean
    public ApiKeyDataLoaderBridge scorpioApiKeyDataLoaderBridge(
            ApiKeyProvider apiKeyProvider) {
        return new ApiKeyDataLoaderBridge(apiKeyProvider);
    }

    /**
     * 原生 token 解析分支（默认兜底——oauth 分支经 bean 收集并存）。
     *
     * @return 原生分支
     */
    @Bean
    @ConditionalOnMissingBean(NativeTokenResolver.class)
    public NativeTokenResolver nativeTokenResolver() {
        return new NativeTokenResolver();
    }

    /**

    /**

    /**
     * IP 管控前置 Filter（order +11：traceId 后认证前）。
     *
     * @param ruleSource 规则源 SPI（可空——无管控零开销）
     * @return 注册器
     */
    @Bean
    @ConditionalOnClass(jakarta.servlet.ServletRequest.class)
    @ConditionalOnMissingBean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<IpAccessFilter> ipAccessFilter(
            ObjectProvider<IpAccessRuleSource> ruleSource) {
        IpAccessFilter filter = new IpAccessFilter(ruleSource.getIfAvailable());
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setOrder(11);
        registration.setName("scorpioIpAccessFilter");
        return registration;
    }

    /**
     * 身份写入 Filter（order +12：IP 管控后租户前）。
     *
     * @param resolvers UnifiedTokenResolver bean 收集
     * @return 注册器
     */
    @Bean
    @ConditionalOnClass(jakarta.servlet.ServletRequest.class)
    @ConditionalOnMissingBean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<ExecuteIdentityFilter> executeIdentityFilter(
            @NonNull List<UnifiedTokenResolver> resolvers) {
        ExecuteIdentityFilter filter = new ExecuteIdentityFilter(resolvers);
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setOrder(12);
        registration.setName("scorpioExecuteIdentityFilter");
        return registration;
    }

    /**
     * SaInterceptor 双职责（注解驱动 + global-check 路由拦截——合一装配）。
     *
     * <p>global-check=true 时以 SaRouter 路由模式做全局登录校验（白名单放行）；
     * false 时仅注解鉴权（@SaCheckLogin 不生效的静默裸奔防仄在文档声明）。
     * <b>仅注册 Bean 不会自动生效</b>——由下方 Configurer 挂载 MVC 链。</p>
     *
     * <p><b>policy 接线</b>（26 号 Q-B 裁决语义序：白名单命中 &gt; context
     * needAuth=false &gt; 默认拦截）：白名单经 SaRouter.notMatch 天然先行；
     * check 内首行判读 {@code PolicyAuthDecider}（policy 在场才注入，缺席
     * null 走原鉴权——26 号 Q9 policy 是增强非前置）。needAuth=true 不收紧
     * 不放松。</p>
     *
     * @param resolverProvider     统一分流消费链 Provider
     * @param policyDeciderProvider 策略鉴权判读 Provider（可空——policy 缺席原语义）
     * @return SaInterceptor 实例
     */
    @Bean
    @ConditionalOnClass(jakarta.servlet.ServletRequest.class)
    @ConditionalOnMissingBean
    public cn.dev33.satoken.interceptor.SaInterceptor scorpioSaInterceptor(
            org.springframework.beans.factory.ObjectProvider<UnifiedTokenResolver> resolverProvider,
            org.springframework.beans.factory.ObjectProvider<PolicyAuthDecider> policyDeciderProvider,
            org.springframework.beans.factory.ObjectProvider<ExcludePathContributor> excludeContributorProvider) {
        PolicyAuthDecider policyDecider = policyDeciderProvider.getIfAvailable();
        if (properties.isGlobalCheck()) {
            // 合并白名单（内置 + 文档路径 + 业务追加 + 框架模块贡献[第四级]——
            // 28 号 open 批 0：@OpenApi 收集路径贡献进此级；契约：进白名单只免
            // 登录校验不免防线（贡献方自带防线链）
            java.util.List<String> allExcludes = new java.util.ArrayList<>(AuthExcludePaths.getBuiltinPaths());
            allExcludes.addAll(AuthExcludePaths.getDocPaths());
            allExcludes.addAll(properties.getExcludeUrls());
            excludeContributorProvider.orderedStream()
                    .flatMap(contributor -> contributor.excludePaths().stream())
                    .distinct()
                    .forEach(allExcludes::add);
            // 统一分流消费链（17 号 Q-A13 半成品补全——2026-11-01 实测发现：
            // ExecuteIdentityFilter 仅声明收集 resolver 而未消费，AK- 机器身份
            // 落 StpUtil 主校验链恒拒 INVALID_TOKEN）
            java.util.List<UnifiedTokenResolver> resolvers = resolverProvider.orderedStream().toList();
            return new cn.dev33.satoken.interceptor.SaInterceptor(handler -> {
                cn.dev33.satoken.router.SaRouter.match("/**")
                        .notMatch(allExcludes.toArray(new String[0]))
                        .check(r -> {
                            // 26 号 Q-B：context needAuth=false 匿名放行（白名单已先行）
                            if (ObjectUtil.isNotNull(policyDecider) && policyDecider.skipAuth()) {
                                return;
                            }
                            String tokenValue = StpUtil.getTokenValueNotCut();
                            if (ObjectUtil.isNotNull(tokenValue) && !tokenValue.isEmpty()) {
                                for (UnifiedTokenResolver resolver : resolvers) {
                                    if (resolver.supports(tokenValue)) {
                                        // 命中分流：解析器自行校验并抛协议语义异常
                                        // （如 ApiKeyResolver——校验通过即放行，身份由
                                        // ExecuteIdentityFilter 请求级补写）
                                        resolver.resolve(tokenValue);
                                        return;
                                    }
                                }
                            }
                            StpUtil.checkLogin();
                        });
            });
        }
        return new cn.dev33.satoken.interceptor.SaInterceptor();
    }

    /**
     * SaInterceptor 的 MVC 挂载器（2026-10-31 example-auth 实测缺陷回填）：
     * HandlerInterceptor <b>注册为 Bean 不会自动生效</b>（非 Spring Security
     * Filter 模式）——必须经 WebMvcConfigurer.addInterceptors 挂载。此前仅
     * 注册 Bean，@SaCheckPermission/@SaCheckRole 与 globalCheck 路由拦截
     * 全部静默裸奔（无 token 用户可访问 admin:panel）——本 Configurer 补挂载。
     *
     * @param saInterceptor 上述 SaInterceptor Bean
     * @return WebMvcConfigurer（MVC 拦截器注册）
     */
    @Bean
    @ConditionalOnClass(name = {"cn.dev33.satoken.interceptor.SaInterceptor",
            "org.springframework.web.servlet.config.annotation.WebMvcConfigurer"})
    @ConditionalOnMissingBean(name = "scorpioSaInterceptorConfigurer")
    public org.springframework.web.servlet.config.annotation.WebMvcConfigurer scorpioSaInterceptorConfigurer(
            cn.dev33.satoken.interceptor.SaInterceptor saInterceptor) {
        return new org.springframework.web.servlet.config.annotation.WebMvcConfigurer() {
            @Override
            public void addInterceptors(
                    org.springframework.web.servlet.config.annotation.@NonNull InterceptorRegistry registry) {
                registry.addInterceptor(saInterceptor).addPathPatterns("/**");
            }
        };
    }

    /**
     * 登录门面（业务唯一登录 API——策略注册表 + 复合 id + Session 预载 + 审计钩子一体）。
     *
     * @param strategies   登录策略列表（Spring 收集）
     * @param authProvider 用户 SPI
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean
    public AuthFacade authFacade(java.util.List<LoginStrategy> strategies, AuthProvider authProvider,
            java.util.List<LoginResultEnhancer> resultEnhancers,
            org.springframework.core.env.Environment environment,
            org.springframework.context.ApplicationEventPublisher eventPublisher) {
        // 租户语义开关经属性读（auth 对 tenant 模块零类依赖）：
        // scorpio.tenant.multi-tenant=true 即租户协议语义开；缺省（无 tenant 模块）false
        boolean tenantSemantic = Boolean.parseBoolean(
                environment.getProperty("scorpio.tenant.multi-tenant", "false"));
        return new AuthFacade(strategies, authProvider, properties, resultEnhancers, tenantSemantic,
                eventPublisher);
    }

    /**
     * Sa-Token 事件桥（侦听器→四生命周期事件转发 + 审计钩子）。
     *
     * @param eventPublisher 事件发布器
     * @param authProvider   用户 SPI
     * @return 事件桥
     */
    @Bean
    @ConditionalOnMissingBean(cn.dev33.satoken.listener.SaTokenListener.class)
    public AuthTokenListenerBridge authTokenListenerBridge(
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            AuthProvider authProvider) {
        return new AuthTokenListenerBridge(eventPublisher, authProvider);
    }
}
