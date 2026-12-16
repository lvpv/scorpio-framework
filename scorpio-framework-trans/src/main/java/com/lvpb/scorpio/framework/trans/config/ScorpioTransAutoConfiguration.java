package com.lvpb.scorpio.framework.trans.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.aop.TranslateResultAspect;
import com.lvpb.scorpio.framework.trans.cache.InProcessTransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCache;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import com.lvpb.scorpio.framework.trans.dict.DictChangedEvent;
import com.lvpb.scorpio.framework.trans.dict.TransDictProviderAdapter;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.mask.TransMasker;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * trans 自动装配。cache、crypto、excel 都是可选桥，主类不引用它们的类型。
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration(
        beforeName = "com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration",
        afterName = {
                "com.lvpb.scorpio.framework.cache.config.ScorpioCacheAutoConfiguration",
                "com.lvpb.scorpio.framework.crypto.config.ScorpioCryptoAutoConfiguration"
        })
@EnableAspectJAutoProxy(proxyTargetClass = true)
@ConditionalOnProperty(prefix = TransConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioTransProperties.class)
public class ScorpioTransAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioTransProperties properties;

    /**
     * @param applicationContext 上下文
     * @param properties         配置
     */
    public ScorpioTransAutoConfiguration(ApplicationContext applicationContext, ScorpioTransProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * cache 缺席时的进程内缓存。受管通道由嵌套桥先注册。
     *
     * @param properties 配置
     * @return 进程内缓存
     */
    @Bean
    @ConditionalOnMissingBean(TransCache.class)
    public TransCache transCache(ScorpioTransProperties properties) {
        return new InProcessTransCache(properties);
    }

    /**
     * @param properties     配置
     * @param dictProviders  字典实现
     * @param nameProviders  展示名实现
     * @param transCache     缓存
     * @param masker         脱敏桥
     * @return 翻译门面
     */
    @Bean
    @ConditionalOnMissingBean(TranslationService.class)
    public TranslationService translationService(ScorpioTransProperties properties,
                                                 ObjectProvider<DictLabelProvider> dictProviders,
                                                 ObjectProvider<DisplayNameProvider> nameProviders,
                                                 ObjectProvider<TransCache> transCache,
                                                 ObjectProvider<TransMasker> masker) {
        return new TranslationService(properties,
                dictProviders.orderedStream().toList(),
                nameProviders.orderedStream().toList(),
                transCache.getIfAvailable(),
                masker.getIfAvailable());
    }

    /**
     * @param translationService 翻译门面
     * @return 返回值切面
     */
    @Bean
    @ConditionalOnMissingBean
    public TranslateResultAspect translateResultAspect(TranslationService translationService) {
        return new TranslateResultAspect(translationService);
    }

    /**
     * @param services 翻译门面
     * @param caches   缓存
     * @return 字典变更监听
     */
    @Bean
    public DictChangedListener dictChangedListener(ObjectProvider<TranslationService> services,
                                                   ObjectProvider<TransCache> caches) {
        return new DictChangedListener(services.getIfAvailable(), caches.getIfAvailable());
    }

    @Override
    public void afterSingletonsInstantiated() {
        Object cacheBean = applicationContext.getBeanProvider(TransCache.class).getIfAvailable();
        String cacheMode;
        if (cacheBean == null) {
            cacheMode = "未装配";
        } else if (cacheBean instanceof InProcessTransCache) {
            cacheMode = "进程内";
        } else {
            cacheMode = "受管通道";
        }
        long dicts = applicationContext.getBeanProvider(DictLabelProvider.class).orderedStream().count();
        long names = applicationContext.getBeanProvider(DisplayNameProvider.class).orderedStream().count();
        boolean excelBridge = applicationContext.containsBean("transDictProviderAdapter");
        boolean mask = applicationContext.getBeanProvider(TransMasker.class).getIfAvailable() != null;
        log.info("[scorpio] trans 已装配（缓存: {} | 字典 Provider: {} | 展示名: {} | excel 桥: {} | 脱敏: {} | 策略: {}·{} | 租户隔离: {}）",
                cacheMode,
                dicts,
                names,
                excelBridge ? "已接" : "未接",
                mask ? "已接" : "未接",
                properties.getUnknownValuePolicy(),
                properties.isStrictProviderErrors() ? "strict" : "fail-open",
                properties.isTenantIsolation());
    }

    /**
     * cache 在 classpath 且存在客户端 Bean 时改走受管通道。
     */
    @Configuration(proxyBeanMethods = false)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.cache.client.CacheClient")
    static class CacheBridgeConfiguration {

        private static final String CACHE_CLIENT = "com.lvpb.scorpio.framework.cache.client.CacheClient";

        /**
         * @param properties         配置
         * @param applicationContext 上下文
         * @return 受管翻译缓存
         */
        @Bean
        @ConditionalOnBean(type = CACHE_CLIENT)
        @ConditionalOnMissingBean(TransCache.class)
        public TransCache cacheClientTransCache(ScorpioTransProperties properties, ApplicationContext applicationContext) {
            try {
                Class<?> type = Class.forName(CACHE_CLIENT);
                Object client = applicationContext.getBean(type);
                return new com.lvpb.scorpio.framework.trans.cache.CacheClientTransCache(
                        (com.lvpb.scorpio.framework.cache.client.CacheClient) client, properties);
            } catch (ClassNotFoundException ex) {
                throw new FrameworkException(TransReason.TRANS_PROVIDER_FAILED, "缓存客户端不在 classpath", ex);
            }
        }
    }

    /**
     * crypto 在 classpath 且存在脱敏 Bean 时注册反射桥。本配置不把该类型写进翻译主类。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService")
    static class CryptoBridgeConfiguration {

        private static final String DESENSITIZE_SERVICE =
                "com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService";

        /**
         * @param applicationContext 上下文
         * @return 脱敏桥
         */
        @Bean
        @ConditionalOnBean(type = DESENSITIZE_SERVICE)
        @ConditionalOnMissingBean(TransMasker.class)
        public TransMasker transMasker(ApplicationContext applicationContext) {
            try {
                Class<?> type = Class.forName(DESENSITIZE_SERVICE);
                return new ReflectiveTransMasker(applicationContext.getBean(type));
            } catch (ClassNotFoundException ex) {
                throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "脱敏服务不在 classpath", ex);
            }
        }
    }

    /**
     * excel 在场且已有字典实现时注册导出桥。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider")
    @ConditionalOnBean(DictLabelProvider.class)
    static class ExcelBridgeConfiguration {

        /**
         * @param translationService 翻译门面
         * @return excel 字典桥
         */
        @Bean
        @ConditionalOnMissingBean(TransDictProviderAdapter.class)
        public TransDictProviderAdapter transDictProviderAdapter(TranslationService translationService) {
            return new TransDictProviderAdapter(translationService);
        }
    }

    /**
     * 字典变更只清字典缓存。只保留提交后监听；无事务时立即执行。本模块不发布事件。
     */
    @Slf4j
    public static class DictChangedListener {

        private final @Nullable TranslationService translationService;
        private final @Nullable TransCache cache;

        DictChangedListener(@Nullable TranslationService translationService, @Nullable TransCache cache) {
            this.translationService = translationService;
            this.cache = cache;
        }

        /**
         * @param event 字典变更
         */
        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        public void onDictChanged(DictChangedEvent event) {
            if (translationService != null) {
                translationService.clearDictCache();
            } else if (cache != null) {
                cache.clearDict();
            }
            log.debug("[scorpio][trans] 字典变更已清字典缓存: type={}", event == null ? null : event.dictType());
        }
    }
}
