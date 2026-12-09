package com.lvpb.scorpio.framework.social.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.social.client.DingTalkSocialClient;
import com.lvpb.scorpio.framework.social.client.GiteeSocialClient;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.exception.SocialReason;
import com.lvpb.scorpio.framework.social.service.SocialClientRegistry;
import com.lvpb.scorpio.framework.social.service.SocialLoginService;
import com.lvpb.scorpio.framework.social.spi.SocialAccountStore;
import com.lvpb.scorpio.framework.social.spi.SocialClient;
import com.lvpb.scorpio.framework.social.spi.SocialPlatformConfigSource;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 社交模块装配（缺省关）。
 *
 * <p>必需：{@link SocialAccountStore}、{@link AuthSession}。
 * 配置：yml {@code scorpio.social.platforms.*} 和/或业务 {@link SocialPlatformConfigSource}
 *（业务 SPI 优先于 yml，先命中完整配置先用、不合并）。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = SocialConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioSocialProperties.class)
public class ScorpioSocialAutoConfiguration implements SmartInitializingSingleton {

    private final @NonNull ObjectProvider<SocialAccountStore> accountStoreProvider;
    private final @NonNull ObjectProvider<SocialLoginService> loginServiceProvider;

    /**
     * @param accountStoreProvider 绑定存储
     * @param loginServiceProvider 登录编排（启动日志）
     */
    public ScorpioSocialAutoConfiguration(
            @NonNull ObjectProvider<SocialAccountStore> accountStoreProvider,
            @NonNull ObjectProvider<SocialLoginService> loginServiceProvider) {
        this.accountStoreProvider = accountStoreProvider;
        this.loginServiceProvider = loginServiceProvider;
    }

    /**
     * yml 配置源。
     *
     * @param properties 模块配置
     * @return 配置源
     */
    @Bean
    @ConditionalOnMissingBean(PropertiesSocialPlatformConfigSource.class)
    public PropertiesSocialPlatformConfigSource propertiesSocialPlatformConfigSource(
            ScorpioSocialProperties properties) {
        return new PropertiesSocialPlatformConfigSource(properties);
    }

    /**
     * 钉钉连接器。
     *
     * @return 连接器
     */
    @Bean
    @ConditionalOnMissingBean(DingTalkSocialClient.class)
    public DingTalkSocialClient dingTalkSocialClient() {
        return new DingTalkSocialClient();
    }

    /**
     * 码云连接器。
     *
     * @return 连接器
     */
    @Bean
    @ConditionalOnMissingBean(GiteeSocialClient.class)
    public GiteeSocialClient giteeSocialClient() {
        return new GiteeSocialClient();
    }

    /**
     * 连接器注册表。
     *
     * @param clients 全部 SocialClient
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public SocialClientRegistry socialClientRegistry(List<SocialClient> clients) {
        return new SocialClientRegistry(clients);
    }

    /**
     * 登录编排。
     *
     * @param registry      注册表
     * @param configSources 配置源列表
     * @param accountStore  绑定存储
     * @param authSession   会话
     * @return 服务
     */
    @Bean
    @ConditionalOnBean({SocialAccountStore.class, AuthSession.class})
    @ConditionalOnMissingBean
    public SocialLoginService socialLoginService(
            SocialClientRegistry registry,
            List<SocialPlatformConfigSource> configSources,
            SocialAccountStore accountStore,
            AuthSession authSession) {
        return new SocialLoginService(registry, configSources, accountStore, authSession);
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (ObjectUtil.isNull(accountStoreProvider.getIfAvailable())) {
            throw new FrameworkException(SocialReason.SOCIAL_ACCOUNT_STORE_REQUIRED);
        }
        SocialLoginService service = loginServiceProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(service)) {
            log.info("[scorpio][social] 已装配，平台={}", service.platforms());
        } else {
            log.warn("[scorpio][social] SocialAccountStore/AuthSession 未齐，SocialLoginService 未创建");
        }
    }
}
