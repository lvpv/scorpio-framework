package com.lvpb.scorpio.framework.trans.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.trans.annotation.TranslateResult;
import com.lvpb.scorpio.framework.trans.aop.TranslateResultAspect;
import com.lvpb.scorpio.framework.trans.cache.CacheClientTransCache;
import com.lvpb.scorpio.framework.trans.cache.InProcessTransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCache;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import com.lvpb.scorpio.framework.trans.dict.DictChangedEvent;
import com.lvpb.scorpio.framework.trans.dict.StoreDictLabelProvider;
import com.lvpb.scorpio.framework.trans.dict.TransDictProviderAdapter;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import com.lvpb.scorpio.framework.trans.store.DictDataStore;
import com.lvpb.scorpio.framework.trans.store.DictTypeStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.util.List;

/**
 * trans 模块自动装配（33 号 Q10——四开关联动+S3 防线第八次+自知）。
 *
 * <p><b>装配条件链</b>（双层评审 G2 冻结；B-5-5 削面修订）：enabled 总闸 →
 * 基础面（内核/切面——无条件 A 场景即得）；cache-enabled + CacheClient 在场 →
 * 受管通道/缺席 → 进程内简版；mask-enabled + crypto 在场 → 脱敏协作；
 * dict-store-enabled + DictDataStore Bean 在场（能力中心/业务注册——B-5-5
 * 削面后实现不再随 jar）→ 官方 Provider 桥接 /缺席 → Bean 体内防线
 * TRANS_DICT_STORE_REQUIRED 显式报错；ExcelDictProvider 类在场 → G4 桥接。</p>
 *
 * <p><b>顺序敏感点处置</b>（双层评审 G2 发现）：TransDictProviderAdapter
 * 注入 ObjectProvider&lt;DictLabelProvider&gt;（非具体实现）——官方/业务/
 * 缺席三态自适应装配顺序无感。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = TransConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioTransProperties.class)
public class ScorpioTransAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioTransProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面
     */
    public ScorpioTransAutoConfiguration(ApplicationContext applicationContext,
                                         ScorpioTransProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    // ==================== 基础面（A 场景即得） ====================

    /**
     * 翻译缓存（cache-enabled 开才装配；CacheClient 在场走受管通道
     * TENANT 档+MULTI 广播，缺席进程内简版——Q1 可选增强语义）。
     *
     * @param properties    配置面
     * @param cacheProvider CacheClient Provider（可空）
     * @return 缓存实现
     */
    @Bean
    @ConditionalOnMissingBean(TransCache.class)
    @ConditionalOnProperty(prefix = TransConstants.CONFIG_PREFIX, name = "cache-enabled", havingValue = "true", matchIfMissing = true)
    public TransCache transCache(ScorpioTransProperties properties,
                                 ObjectProvider<CacheClient> cacheProvider) {
        CacheClient cacheClient = cacheProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(cacheClient)) {
            return new CacheClientTransCache(cacheClient, properties);
        }
        return new InProcessTransCache(properties);
    }

    /**
     * 翻译编排门面（内核——注解/切面/手动调用的唯一入口）。
     *
     * @param properties          配置面
     * @param dictProvider        字典 Provider（可空——业务或官方，缺席全按未知值）
     * @param nameProviders       展示名 Provider 集（type 注册表装配层建）
     * @param transCache          翻译缓存（可空——cache-enabled=false 时）
     * @param desensitizeProvider 脱敏服务（可空——crypto 缺席 maskType 不生效）
     * @return 编排门面
     */
    @Bean
    @ConditionalOnMissingBean(TranslationService.class)
    public TranslationService translationService(ScorpioTransProperties properties,
                                                 ObjectProvider<DictLabelProvider> dictProvider,
                                                 List<DisplayNameProvider> nameProviders,
                                                 ObjectProvider<TransCache> transCache,
                                                 ObjectProvider<DesensitizeService> desensitizeProvider) {
        return new TranslationService(properties, dictProvider.getIfAvailable(),
                nameProviders, transCache.getIfAvailable(), desensitizeProvider.getIfAvailable());
    }

    /**
     * 方法级切面（@TranslateResult）。
     *
     * @param translationService 编排门面
     * @return 切面
     */
    @Bean
    @ConditionalOnMissingBean
    public TranslateResultAspect translateResultAspect(TranslationService translationService) {
        return new TranslateResultAspect(translationService);
    }

    /**
     * 字典变更监听（Q5 失效链——DictChangedEvent → 整清翻译缓存；
     * MULTI 模式自动广播多实例）。
     *
     * @param transCache 翻译缓存
     * @return 监听器
     */
    @Bean
    public DictChangedListener dictChangedListener(ObjectProvider<TransCache> transCache) {
        return new DictChangedListener(transCache.getIfAvailable());
    }

    // ==================== 官方字典域（dict-store-enabled） ====================

    /**
     * 官方字典 Provider 装配域（B-5-5 削面重构——原 DictStoreConfiguration 嵌套域
     * 整删：Mapper 扫描+两 Mybatis Store+Provider 三层装配随 store.mybatis 官方
     * 实现一并移除，实现归能力中心 CenterDictDataStore/CenterDictTypeStore 或业务
     * 注册自定义 Store Bean）。
     *
     * <p><b>为何独立嵌套配置类而非主类 @Bean</b>（装配时序实证——SF7
     * ConfigurationClassParser.processMemberClasses 以 OrderComparator.sort
     * 排成员类、@Order 相同保持 getMemberClasses() 声明序，LinkedHashSet 保
     * 插入序、loadBeanDefinitions 按此迭代——@ConditionalOnBean 只能看到
     * "更早注册"的 Bean 定义）：下游 ExcelBridgeConfiguration 的
     * @ConditionalOnBean(DictLabelProvider.class) 依赖本域 Bean 定义<b>先于</b>
     * 桥域注册。本域显式 @Order(Ordered.HIGHEST_PRECEDENCE) 确定最先处理，
     * 桥域默认序在后必然可见——时序由注解显式锚定，不靠 JVM 成员声明运气
     * （旧版 mybatisDictLabelProvider 在嵌套 DictStoreConfiguration 里恰好
     * 声明在桥前才成立）。</p>
     *
     * <p>本域 Bean 是两 Store SPI → DictLabelProvider 的官方桥接编排件（非 SQL
     * 实现——StoreDictLabelProvider 零 mybatis 依赖），业务自定义 Provider Bean
     * 恒优先（@ConditionalOnMissingBean）。dict-store-enabled 开启才装配；
     * DictDataStore 缺席时 Bean 体内防线显式失败（S-Fail——excel excelTaskExecutor
     * 同款模式，早于任何消费方实例化）。DictTypeStore 可缺席（治理校验跳过——
     * 两 Store 独立注册场景宽容）。</p>
     *
     * <p><b>注册顺序契约</b>：Store Bean 需先于本域可见——业务 @Configuration
     * 显式注册天然满足；能力中心走自动装配需 @AutoConfigureBefore(本主类)。</p>
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnProperty(prefix = TransConstants.CONFIG_PREFIX, name = "dict-store-enabled", havingValue = "true")
    static class StoreProviderConfiguration {

        /**
         * 官方字典 Provider。
         *
         * @param dataStoreProvider 数据 Store Provider（可空——缺席走防线）
         * @param typeStoreProvider 类型 Store Provider（可空——治理缺席宽容）
         * @return 官方字典 Provider
         */
        @Bean
        @ConditionalOnMissingBean(DictLabelProvider.class)
        public DictLabelProvider storeDictLabelProvider(ObjectProvider<DictDataStore> dataStoreProvider,
                                                        ObjectProvider<DictTypeStore> typeStoreProvider) {
            DictDataStore dataStore = dataStoreProvider.getIfAvailable();
            if (ObjectUtil.isNull(dataStore)) {
                // 防线（第八次 S3——Bean 体内早炸，先于消费方实例化）
                throw new FrameworkException(TransReason.TRANS_DICT_STORE_REQUIRED);
            }
            return new StoreDictLabelProvider(dataStore, typeStoreProvider.getIfAvailable());
        }
    }

    // ==================== excel G4 桥接（Q9-Ext——闭环最后一环） ====================

    /**
     * G4 适配器装配域（评审 P1-4 重构——原实现 @Bean 返回 Object 且 delegate
     * 缺席时返回 null：Spring 注册 NullBean 占位非常规+返回类型丢失类型安全
     * [业务无法 @ConditionalOnBean 引用]。重构为<b>嵌套条件装配</b>：
     * excel 类在场（@ConditionalOnClass）+ DictLabelProvider Bean 在场
     * （@ConditionalOnBean）双条件才加载本域——缺席即整个配置类不注册，
     * 零 NullBean；返回具体类型）。
     *
     * <p>delegate 注入 DictLabelProvider Bean 本身（装配顺序无感——容器
     * 保证 @ConditionalOnBean 的依赖在位；官方/业务实现由
     * StoreProviderConfiguration.storeDictLabelProvider 的
     * @ConditionalOnMissingBean 决定）。</p>
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider")
    @ConditionalOnBean(DictLabelProvider.class)
    static class ExcelBridgeConfiguration {

        /**
         * G4 适配器（三映射——excel 模板下拉/导入校验/导出翻译即刻激活）。
         *
         * @param delegate 字典 Provider（官方或业务——容器在位的唯一实现）
         * @return 适配器
         */
        @Bean
        @ConditionalOnMissingBean(TransDictProviderAdapter.class)
        public TransDictProviderAdapter transDictProviderAdapter(DictLabelProvider delegate) {
            return new TransDictProviderAdapter(delegate);
        }
    }

    // ==================== 启动收口 ====================

    /**
     * 自知（B-5-5 削面：原 S3 防线移入 storeDictLabelProvider Bean 体内——
     * 早炸且不误伤业务自带 Provider 场景；此处仅自知日志）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        logSelfAwareness();
    }

    /**
     * 自知（启动日志——档位/缓存/Provider/桥/策略五维）。
     */
    private void logSelfAwareness() {
        Object dictStore = applicationContext.getBeanProvider(DictTypeStore.class).getIfAvailable();
        Object cacheImpl = applicationContext.getBeanProvider(TransCache.class).getIfAvailable();
        List<DisplayNameProvider> nameProviders = applicationContext.getBeanProvider(DisplayNameProvider.class)
                .orderedStream().toList();
        Object dictProvider = applicationContext.getBeanProvider(DictLabelProvider.class).getIfAvailable();
        // F23 同款第三例（F27）：adapter 的类型层级含 excel optional 接口——getBeanProvider
        // 触发 TransDictProviderAdapter 类加载 → defineClass 解析父接口 ExcelDictProvider →
        // excel 缺席时 NoClassDefFoundError 炸启动（logSelfAwareness:297）。
        // 改按 Bean 名字符串探测（不触发该类加载），在场才安全引用。
        boolean excelBridgePresent = applicationContext.containsBean("transDictProviderAdapter");
        Object adapter = excelBridgePresent
                ? applicationContext.getBeanProvider(TransDictProviderAdapter.class).getIfAvailable()
                : null;
        log.info("[scorpio] trans {} 已装配（缓存: {} | 字典: {} | Dict Provider: {} | DisplayName: {} 个 | "
                        + "excel 桥: {} | 策略: {}·{} | 治理: {}{}）",
                VersionUtils.resolveRevision(ScorpioTransAutoConfiguration.class),
                ObjectUtil.isNull(cacheImpl) ? "关闭"
                        : cacheImpl instanceof CacheClientTransCache ? "CacheClient 受管通道" : "进程内简版",
                ObjectUtil.isNotNull(dictStore) ? "Store 在位" : "未供表（业务自定义 Provider 或无字典）",
                ObjectUtil.isNotNull(dictProvider) ? "在位" : "缺席（字典链路全按未知值）",
                nameProviders.size(),
                ObjectUtil.isNotNull(adapter) ? "已接（excel 三消费点激活）" : "未接",
                properties.getUnknownValuePolicy(),
                properties.isStrictProviderErrors() ? "strict" : "fail-open",
                properties.isMaskEnabled() ? "脱敏" : "",
                properties.isPermissionEnabled() ? "+权限" : "");
    }

    /**
     * 字典变更监听器（DictChangedEvent → clearAll）。
     */
    static class DictChangedListener {

        private final TransCache cache;

        DictChangedListener(TransCache cache) {
            this.cache = cache;
        }

        /**
         * 事件处理（整清——MULTI 自动广播多实例失效）。
         *
         * <p>P1-32 修复：AFTER_COMMIT 时机——此前事件在业务事务内同步发布即时整清，
         * 字典写事务提交前的窗口里并发翻译请求查 DB 读到未提交旧值并回填，事务
         * 提交后缓存内为旧值，失效链被竞态击穿直至 TTL；挂提交后清则窗口闭合
         * （无事务现场立即清——管理端直改等场景）。</p>
         *
         * @param event 变更事件
         */
        @EventListener
        @org.springframework.transaction.event.TransactionalEventListener(
                phase = org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT,
                fallbackExecution = true)
        public void onDictChanged(DictChangedEvent event) {
            if (ObjectUtil.isNotNull(cache)) {
                cache.clearAll();
                log.debug("[scorpio][trans] 字典变更整清翻译缓存: type={}", event.dictType());
            }
        }
    }
}
