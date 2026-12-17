package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.apikey.SaApiKeyManager;
import com.lvpb.scorpio.framework.auth.apikey.ApiKeyDataConfiguration;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenSettingsManager;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import com.lvpb.scorpio.framework.auth.spi.ip.IpAccessRuleSource;
import com.lvpb.scorpio.framework.auth.spi.policy.PolicyAuthDecider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

/**
 * auth 自动装配入口：导入分片配置 + 启动期校验/安装。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Slf4j
@RequiredArgsConstructor
@AutoConfiguration
@EnableConfigurationProperties(ScorpioAuthProperties.class)
@Import({
        AuthCoreConfiguration.class,
        AuthWebConfiguration.class,
        AuthGlobalLoginConfiguration.class,
        AuthPolicyConfiguration.class
        // AuthRedissonDaoConfiguration：独立 AutoConfiguration，须 after Redisson，勿 @Import
})
public class ScorpioAuthAutoConfiguration implements SmartInitializingSingleton {

    private final @NonNull ApplicationContext applicationContext;
    private final @NonNull ScorpioAuthProperties properties;

    @Override
    public void afterSingletonsInstantiated() {
        AuthProviders.requireUnique(applicationContext.getBeanProvider(AuthProvider.class));
        applicationContext.getBeanProvider(SaTokenSettingsManager.class)
                .ifAvailable(SaTokenSettingsManager::install);
        applicationContext.getBeanProvider(ApiKeyDataConfiguration.class)
                .ifAvailable(bridge -> {
                    SaApiKeyManager.setSaApiKeyDataLoader(bridge);
                    log.info("[scorpio][auth] SaApiKeyDataLoader → ApiKeyProvider");
                });
        if (!properties.isGlobalCheck()) {
            log.warn("[scorpio][auth] globalCheck=false：全局登录过滤器未挂载，未登录请求可能直达业务（仅注解鉴权时生效）");
        }
        String daoName = SaManager.getSaTokenDao().getClass().getSimpleName();
        if (!daoName.contains("Redisson")) {
            log.warn("[scorpio][auth] 会话 Dao={}（非 Redisson）——无 RedissonClient 时重启丢登录态", daoName);
        }
        log.info("[scorpio][auth] 已装配（ApiKey={}, IP={}, policy={}, globalCheck={}, permissionSource={}, dao={}）",
                applicationContext.getBeanNamesForType(ApiKeyProvider.class).length > 0,
                applicationContext.getBeanNamesForType(IpAccessRuleSource.class).length > 0,
                applicationContext.getBeanNamesForType(PolicyAuthDecider.class).length > 0,
                properties.isGlobalCheck(),
                properties.getPermissionSource(),
                daoName);
    }
}
