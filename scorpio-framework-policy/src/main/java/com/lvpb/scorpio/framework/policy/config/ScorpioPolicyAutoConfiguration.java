package com.lvpb.scorpio.framework.policy.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.policy.web.PolicyFilter;
import com.lvpb.scorpio.framework.policy.snapshot.PolicyRefreshBroadcaster;
import com.lvpb.scorpio.framework.policy.resolve.PolicyResolver;
import com.lvpb.scorpio.framework.policy.snapshot.PolicySnapshot;
import com.lvpb.scorpio.framework.policy.model.PolicyStore;
import com.lvpb.scorpio.framework.policy.snapshot.RedissonPolicyBroadcaster;
import com.lvpb.scorpio.framework.policy.constant.PolicyConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * policy 模块自动装配（26 号规格——批 4 装配收口）
 *
 * <p><b>本模块对外 SPI 清单</b>（§5.2 归属声明）：</p>
 * <ul>
 *   <li>{@code PolicyStore}（<b>S-Degrade</b>——策略覆盖行数据源 SPI，表结构归
 *       业务 system 模块实现；无默认实现、无 DB 部署不注册——缺失=DB 零覆盖行
 *       合法态全接口默认，常态非故障不 WARN）</li>
 * </ul>
 * <p>其余公开面为 API 非 SPI：{@code RequestPolicyContext.getPolicy}（五模块消费方
 * 共读入口——null-tolerant）/ {@code PolicySnapshot.refresh}（管理端变更接线）/
 * {@code PolicyOverrideValidator.validate}（Store 实现写入端校验）/
 * {@code PolicyOverride}（Store 实现行映射载体，紧凑构造器 null 编码归一）。
 * 全部 Bean 可让渡（@ConditionalOnMissingBean）。</p>
 *
 * <p><b>装配内容</b>：解析器 → 快照 → 刷新广播（条件装配）→ PolicyFilter
 * （web 环境）。</p>
 *
 * <p><b>底座纪律</b>（外层类零 Redisson 类字面量——tenant 实测教训"缺类场景
 * .class 引用直接 TypeNotPresentException 炸启动"免疫）：广播实现经嵌套
 * {@link BroadcastConfiguration} 条件装配（Redisson 类在场才加载）；Redisson
 * Bean 缺席（类在场但未装配）降级 {@link PolicyRefreshBroadcaster#NO_OP}
 * 单实例模式——装配不炸启动。</p>
 *
 * <p><b>启动自知</b>：严格初始加载（非法覆盖行 fail-fast 拒启动）→ 定时校准
 * 启动 → Store/广播/校准/默认五维全量明示。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = PolicyConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioPolicyProperties.class)
public class ScorpioPolicyAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioPolicyProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioPolicyAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                          @NonNull ScorpioPolicyProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 核心解析器（四档匹配 + 字段级合并 + 溯源——纯函数无 Store 依赖）。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public PolicyResolver policyResolver() {
        return new PolicyResolver(properties);
    }

    /**
     * 内存快照（刷新枢纽——Store 可空；广播 Provider 延迟解析打断构造环）。
     *
     * @param storeProvider       Store SPI Provider（可空——无 DB 部署全默认）
     * @param broadcasterProvider 广播 Provider（可空——Redis 缺席单实例）
     * @return 快照
     */
    @Bean
    @ConditionalOnMissingBean
    public PolicySnapshot policySnapshot(ObjectProvider<PolicyStore> storeProvider,
                                         ObjectProvider<PolicyRefreshBroadcaster> broadcasterProvider) {
        return new PolicySnapshot(storeProvider.getIfAvailable(), broadcasterProvider, properties);
    }

    /**
     * 策略 Filter（web 环境注册——contextPath 归一化一次解析；类缺席配置不生效）。
     *
     * <p>方法级条件用字符串形态（protection 先例——配置类已加载态下类字面量
     * 反射解析会触发缺类加载炸启动，字符串形态 ASM/反射双安全）。</p>
     *
     * @param resolver 解析器
     * @param snapshot 快照
     * @return 注册器
     */
    @Bean
    @ConditionalOnClass(name = "jakarta.servlet.ServletRequest")
    @ConditionalOnMissingBean(name = "scorpioPolicyFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<PolicyFilter> scorpioPolicyFilter(
            PolicyResolver resolver, PolicySnapshot snapshot) {
        org.springframework.boot.web.servlet.FilterRegistrationBean<PolicyFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(new PolicyFilter(resolver, snapshot));
        registration.setOrder(PolicyFilter.FILTER_ORDER);
        registration.setName("scorpioPolicyFilter");
        return registration;
    }

    /**
     * 启动自知：严格初始加载（fail-fast）→ 定时校准 → 装配形态全量明示。
     */
    @Override
    public void afterSingletonsInstantiated() {
        PolicySnapshot snapshot = applicationContext.getBean(PolicySnapshot.class);
        // 启动初始加载（非法覆盖行在此暴露——26 号"启动期暴露非法数据"兜底；
        // Store 查询异常已在快照内 fail-open 留空待校准自愈）
        snapshot.reloadStrict();
        snapshot.startCalibration();
        PolicyStore store = applicationContext.getBeanProvider(PolicyStore.class).getIfAvailable();
        PolicyRefreshBroadcaster broadcaster =
                applicationContext.getBeanProvider(PolicyRefreshBroadcaster.class).getIfAvailable();
        boolean broadcastOn = ObjectUtil.isNotNull(broadcaster) && broadcaster != PolicyRefreshBroadcaster.NO_OP;
        log.info("[scorpio] policy {} 已装配（Store: {} | 广播: {} | 覆盖行: {} 条 | 定时校准: {} | "
                        + "默认五维: auth={} tenant={} rateLimit={} encrypt={} log={}）",
                VersionUtils.resolveRevision(ScorpioPolicyAutoConfiguration.class),
                ObjectUtil.isNotNull(store)
                        ? "在场（SPI: " + store.getClass().getSimpleName() + "）"
                        : "缺席（零覆盖行——全接口走默认策略）",
                broadcastOn
                        ? "RTopic " + PolicyConstants.REFRESH_CHANNEL + "（跨实例广播）"
                        : "单实例（手动刷新 + 定时校准）",
                snapshot.current().size(),
                properties.getRefreshInterval().toSeconds() > 0
                        ? properties.getRefreshInterval().toSeconds() + "s"
                        : "关闭",
                properties.getDefaults().isAuth(),
                properties.getDefaults().isTenant(),
                properties.getDefaults().isRateLimit(),
                properties.getDefaults().isEncrypt(),
                properties.getDefaults().isLog());
    }

    /**
     * 广播条件装配（Redisson 类在场才加载本嵌套类——外层类零 Redis 引用）。
     *
     * <p>Redisson <b>Bean</b> 缺席（类在场但未装配，如 spring.data.redis 未配）
     * 时降级 NO_OP 单实例——不炸启动。</p>
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RedissonClient.class)
    static class BroadcastConfiguration {

        /**
         * RTopic 广播器（本实例 refresh 广播他实例；订阅/重连触发重载三防线）。
         *
         * @param redissonProvider Redisson Provider（可空——降级 NO_OP）
         * @param snapshot         快照（广播接收方重载入口）
         * @return 广播器
         */
        @Bean
        @ConditionalOnMissingBean(PolicyRefreshBroadcaster.class)
        public PolicyRefreshBroadcaster policyRefreshBroadcaster(
                ObjectProvider<RedissonClient> redissonProvider, PolicySnapshot snapshot) {
            RedissonClient redisson = redissonProvider.getIfAvailable();
            if (ObjectUtil.isNull(redisson)) {
                log.warn("[scorpio][policy] Redisson Bean 缺席——策略刷新广播降级单实例"
                        + "（本实例 refresh 照常，跨实例经定时校准兜底）");
                return PolicyRefreshBroadcaster.NO_OP;
            }
            return new RedissonPolicyBroadcaster(redisson, PolicyConstants.REFRESH_CHANNEL, snapshot);
        }
    }
}
