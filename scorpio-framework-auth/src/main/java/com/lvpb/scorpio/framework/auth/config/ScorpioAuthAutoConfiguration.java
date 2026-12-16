package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.apikey.SaApiKeyManager;
import cn.dev33.satoken.dao.SaTokenDao;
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
        ensureRedissonSaTokenDao();
        if (!properties.isGlobalCheck()) {
            log.warn("[scorpio][auth] globalCheck=false：全局登录过滤器未挂载，未登录请求可能直达业务（仅注解鉴权时生效）");
        }
        log.info("[scorpio][auth] 已装配（ApiKey={}, IP={}, policy={}, globalCheck={}, permissionSource={}, dao={}）",
                applicationContext.getBeanNamesForType(ApiKeyProvider.class).length > 0,
                applicationContext.getBeanNamesForType(IpAccessRuleSource.class).length > 0,
                applicationContext.getBeanNamesForType(PolicyAuthDecider.class).length > 0,
                properties.isGlobalCheck(),
                properties.getPermissionSource(),
                SaManager.getSaTokenDao().getClass().getSimpleName());
    }

    /**
     * 兜底：classpath 有 sa-token-redisson 且容器有 RedissonClient 时，强制会话落 Redis。
     * 避免 AutoConfiguration 条件/顺序导致仍用内存 Dao，进程重启丢登录态。
     */
    private void ensureRedissonSaTokenDao() {
        SaTokenDao current = SaManager.getSaTokenDao();
        if (current != null && current.getClass().getName().contains("SaTokenDaoForRedisson")) {
            return;
        }
        Class<?> redissonClass;
        Class<?> daoClass;
        try {
            redissonClass = Class.forName("org.redisson.api.RedissonClient");
            daoClass = Class.forName("cn.dev33.satoken.dao.SaTokenDaoForRedisson");
        } catch (ClassNotFoundException ex) {
            log.warn("[scorpio][auth] 未引入 sa-token-redisson，会话为内存 Dao（重启丢登录态）");
            return;
        }
        Object redisson = applicationContext.getBeanProvider(redissonClass).getIfAvailable();
        if (redisson == null) {
            log.warn("[scorpio][auth] 无 RedissonClient，会话为内存 Dao（重启丢登录态）");
            return;
        }
        try {
            SaTokenDao dao = (SaTokenDao) daoClass.getConstructor(redissonClass).newInstance(redisson);
            SaManager.setSaTokenDao(dao);
            log.info("[scorpio][auth] SaTokenDao → Redisson（启动补装，原 Dao={}）",
                    current == null ? "null" : current.getClass().getSimpleName());
        } catch (ReflectiveOperationException ex) {
            log.error("[scorpio][auth] 安装 SaTokenDaoForRedisson 失败", ex);
        }
    }
}
